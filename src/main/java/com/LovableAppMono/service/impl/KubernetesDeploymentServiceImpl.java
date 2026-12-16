package com.LovableAppMono.service.impl;

import com.LovableAppMono.dto.deploy.DeployResponse;
import com.LovableAppMono.service.DeploymentService;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.dsl.ExecListener;
import io.fabric8.kubernetes.client.dsl.ExecWatch;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class KubernetesDeploymentServiceImpl implements DeploymentService {

    private final KubernetesClient kubernetesClient;
    private final StringRedisTemplate redisTemplate;

    private static final String NAMESPACE = "coder-apps";
    private static final String POOL_LABEL = "status";
    private static final String PROJECT_LABEL = "project_id";
    private static final String IDLE = "idle";
    private static final String BUSY = "busy";

    private static final String SYNCER_CONTAINER = "syncer";
    private static final String RUNNER_CONTAINER = "runner";
    private static final String REVERSE_PROXY_PORT = "8090";

    @Override
    public DeployResponse deploy(Long projectId) {
        String domain = ("project-" + projectId + ".app.domain.com").toLowerCase();

        Pod existingPod = findActivePod(projectId);
        if (existingPod != null) {
            registerRoute(domain, existingPod);
            return new DeployResponse("http://" + domain + ":" + REVERSE_PROXY_PORT);
        }

        return claimAndStartNewPod(projectId, domain);
    }

    private DeployResponse claimAndStartNewPod(Long projectId, String domain) {
        Pod candidate = kubernetesClient.pods().inNamespace(NAMESPACE)
                .withLabel(POOL_LABEL, IDLE)
                .list().getItems().stream()
                .filter(p -> p.getStatus() != null && "Running".equals(p.getStatus().getPhase()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("No idle runner available. Please scale up your runner-pool."));

        String podName = candidate.getMetadata().getName();
        log.info("Claiming pod {} for project {}", podName, projectId);

        Pod claimedPod = kubernetesClient.pods()
                .inNamespace(NAMESPACE)
                .withName(podName)
                .edit(p -> {
                    p.getMetadata().getLabels().put(POOL_LABEL, BUSY);
                    p.getMetadata().getLabels().put(PROJECT_LABEL, projectId.toString());
                    return p;
                });

        try {
            String initialSyncCommand = String.format("mc mirror --overwrite minio/projects/%d/ /app/", projectId);
            log.info("Starting initial sync for project {} in pod {}", projectId, podName);
            execCommand(podName, SYNCER_CONTAINER, 60, false, "sh", "-c", initialSyncCommand);

            String watchCommand = String.format(
                    "nohup mc mirror --overwrite --watch minio/projects/%d/ /app/ </dev/null >/app/sync.log 2>&1 &",
                    projectId
            );
            execCommand(podName, SYNCER_CONTAINER, 10, true, "sh", "-c", watchCommand);

            log.info("Installing dependencies for project {} in pod {}", projectId, podName);
            execCommand(podName, RUNNER_CONTAINER, 180, false, "sh", "-c", "npm install");

            String startCommand = "nohup npm run dev -- --host 0.0.0.0 --port 5173 </dev/null >/app/dev.log 2>&1 &";
            log.info("Starting dev server for project {}...", projectId);
            execCommand(podName, RUNNER_CONTAINER, 10, true, "sh", "-c", startCommand);

            String waitPortCommand = "for i in $(seq 1 30); do nc -z 127.0.0.1 5173 && exit 0; sleep 1; done; exit 1";
            execCommand(podName, RUNNER_CONTAINER, 35, false, "sh", "-c", waitPortCommand);

            registerRoute(domain, claimedPod);

            log.info("Deployment successful: http://{}:{}", domain, REVERSE_PROXY_PORT);
            return new DeployResponse("http://" + domain + ":" + REVERSE_PROXY_PORT);
        } catch (Exception e) {
            log.error("Deployment failed for project {}. Releasing pod {}.", projectId, podName, e);
            kubernetesClient.pods().inNamespace(NAMESPACE).withName(podName).delete();
            throw new RuntimeException("Failed to deploy the project with ID: " + projectId, e);
        }
    }

    private void registerRoute(String domain, Pod pod) {
        Pod freshPod = kubernetesClient.pods().inNamespace(NAMESPACE)
                .withName(pod.getMetadata().getName())
                .get();
        String podIp = (freshPod != null && freshPod.getStatus() != null)
                ? freshPod.getStatus().getPodIP()
                : null;

        if (podIp == null || podIp.isBlank()) {
            throw new RuntimeException("Pod is running but has no IP address.");
        }
        redisTemplate.opsForValue().set("route:" + domain.toLowerCase(), podIp + ":5173", 6, TimeUnit.HOURS);
    }

    private void execCommand(String podName, String container, long timeoutSeconds, boolean background, String... command) {
        log.debug("Exec in {}:{} -> {}", podName, container, String.join(" ", command));

        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        CompletableFuture<Integer> exitFuture = new CompletableFuture<>();

        try (ExecWatch ignored = kubernetesClient.pods().inNamespace(NAMESPACE).withName(podName)
                .inContainer(container)
                .writingOutput(stdout)
                .writingError(stderr)
                .usingListener(new ExecListener() {
                    @Override
                    public void onClose(int code, String reason) {
                        exitFuture.complete(code);
                    }

                    @Override
                    public void onFailure(Throwable t, Response failureResponse) {
                        exitFuture.completeExceptionally(t);
                    }
                })
                .exec(command)) {

            if (background) {
                Thread.sleep(750);
            } else {
                exitFuture.get(timeoutSeconds, TimeUnit.SECONDS);
                String err = stderr.toString(StandardCharsets.UTF_8);
                if (!err.isBlank()) {
                    log.warn("Stderr from {}:{} -> {}", podName, container, err);
                }
            }
        } catch (Exception e) {
            log.error("Exec failed in {}:{} | stdout={} | stderr={}",
                    podName,
                    container,
                    stdout.toString(StandardCharsets.UTF_8),
                    stderr.toString(StandardCharsets.UTF_8),
                    e);
            throw new RuntimeException("Pod Execution Failed", e);
        }
    }

    private Pod findActivePod(Long projectId) {
        return kubernetesClient.pods().inNamespace(NAMESPACE)
                .withLabel(PROJECT_LABEL, projectId.toString())
                .withLabel(POOL_LABEL, BUSY)
                .list().getItems().stream()
                .filter(pod -> pod.getStatus() != null && "Running".equals(pod.getStatus().getPhase()))
                .findFirst()
                .orElse(null);
    }
}