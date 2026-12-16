# LovableAppMono — Local `kind` Preview Deployment Pipeline

End-to-end local preview system pairing a **Spring Boot** backend (`LovableAppMono`) and frontend UI with a **`kind`** Kubernetes cluster (`coder-preview`), **Redis** dynamic route table, **Vite** runner pods (`runner-pool`), and **`coder-proxy`** reverse proxy.

## Architecture

1. **Frontend & SSE Stream:** Streams build/deploy progress (`text/event-stream`), renders instant client previews (such as Sandpack), and opens the live cluster preview URL once ready.
2. **Spring Boot Backend (`LovableAppMono`):** `KubernetesDeploymentServiceImpl` claims a `runner-pool` pod in namespace `coder-apps`, syncs project files, starts Vite on `0.0.0.0:5173`, writes `route:<hostname> -> <pod-ip>:5173` into Redis, and returns `http://<hostname>:<port>`.
3. **Cluster Services (`coder-apps` namespace):**
   - `redis-server` / `redis-service` (`6379/TCP`): Stores dynamic `route:<hostname>` mappings.
   - `coder-proxy` / `coder-proxy-svc` (`80/TCP` -> NodePort `32217`): Looks up `route:<hostname>` in Redis and proxies HTTP and WebSocket/HMR traffic to `<pod-ip>:5173`.
   - `runner-pool`: Pods (`2/2` Running) running the synced app and Vite dev server on port `5173`.
   - `minio-service`: `ExternalName` pointing to `host.docker.internal:9000` for host-cluster artifact access.

## Prerequisites

- Docker Desktop / Engine running `kind` cluster `coder-preview`
- `kubectl` configured for `kind-coder-preview`
- Java / Maven / Gradle for Spring Boot (`LovableAppMono`) and Node.js for frontend/Vite

## Running Locally

### 1. Verify Pods and Services in `coder-apps`

```bash
kubectl get pods -n coder-apps -o wide
kubectl get svc -n coder-apps