# KinD Cluster & Redis Reverse Proxy Complete Setup Guide (`instructions.md`)

A single, complete setup file containing all step-by-step instructions and shell commands to spin up a **KinD** (`Kubernetes in Docker`) cluster, deploy `coder-proxy` and `runner-pool` pods in `coder-apps`, register wildcard host routes in **Redis** (`route:<hostname>`), and route HTTP/WebSocket traffic through `coder-proxy` to runner pods (`:5173`).

Starting state assumed on your host machine:
- Frontend app (`npm` / Vite) running
- `LovableAppMono` (Spring Boot / Spring AI monolith) running
- PostgreSQL with `pgvector` running
- MinIO running (`:9000`)
- Redis running (`:6379`) and/or `redis-server` deployed inside `coder-apps`
- `.env` created in your project root

---

## System Architecture

```text
+-----------------------------------------------------------------------------------+
| Host Machine                                                                      |
|                                                                                   |
|  [Frontend (npm / Vite)] ---> [coder-proxy-svc :8090] ---> [Redis (route:<host>)] |
|           |                               |                  (Route Lookup)       |
|           +------> [LovableAppMono Monolith :8080] ----+                          |
|                           |                       |      |                        |
|                           v                       v      |                        |
|                  [PostgreSQL + pgvector]   [MinIO :9000] |                        |
+---------------------------------------------------|------+------------------------+
                                                    | Port Mapping / LoadBalancer (:8090 -> :80)
                                                    v
+-----------------------------------------------------------------------------------+
| KinD Cluster ($KIND_CLUSTER_NAME)                                                 |
| Namespace: coder-apps                                                             |
|                                                                                   |
|  [coder-proxy :80] ---> [runner-pool Pods :5173 (runner + syncer)]                |
|                                |                                                  |
|                                +---> minio-service (ExternalName)                 |
|                                      ---> host.docker.internal:9000 (MinIO)       |
+-----------------------------------------------------------------------------------+
```

---

## Step 0: Load Environment Variables & Identify Your KinD Cluster Name

Load `.env` once at the start of your shell session and verify `KIND_CLUSTER_NAME` (if you haven't created a cluster yet, pick a name such as `coder-kind` and set `KIND_CLUSTER_NAME=coder-kind` in `.env`):

```bash
set -a && source .env && set +a
: "${KIND_CLUSTER_NAME:?Set KIND_CLUSTER_NAME in .env first}"

kind get clusters || true
docker ps --filter "label=io.x-k8s.kind.cluster" --format "{{.Names}} -> cluster: {{.Label \"io.x-k8s.kind.cluster\"}}"
echo "Using KIND_CLUSTER_NAME=$KIND_CLUSTER_NAME"
```

---

## Step 1: Verify Host Prerequisites & Running Local Services

Run these checks to verify your CLI tools (`docker`, `kind`, `kubectl`, `redis-cli`, `envsubst`) and your local host services (PostgreSQL on `:5432`, MinIO on `:9000`, and Redis on `:6379`) are up and reachable:

```bash
docker --version
kind --version
kubectl --version
redis-cli --version
envsubst --version

pg_isready -h localhost -p 5432
curl -sf http://localhost:9000/minio/health/live && echo "MinIO OK"
redis-cli -h localhost -p 6379 PING || true
```

---

## Step 2: Inspect Existing Kubernetes Manifests in `k8s/`

Use your existing manifests under `k8s/` rather than creating a separate `infra/kind/kind-config.yaml`:
- `k8s/infra.yml` — creates `Namespace/coder-apps`, `Service/minio-service` (`ExternalName` -> `host.docker.internal` on `:9000`), and `Deployment/redis-server` (`redis:7-alpine` on `:6379`)
- `k8s/policy.yml` — defines `NetworkPolicy/isolate-project-pods` in `coder-apps` for pods labeled `status: busy` (ingress on TCP `5173` from `app: coder-proxy`; egress to `0.0.0.0/0`)
- `k8s/runner-pods.yml` — defines `Deployment/runner-pool` in `coder-apps` (`replicas: 2`, labels `app: runner`, `status: idle`) with `runner` (`node:20-alpine`, port `5173`, `/app` + `/mnt/pnpm-store`) and `syncer` (`pgsty/mc:latest`, `MC_HOST_minio` using `${MINIO_ACCESS_KEY}` and `${MINIO_ACCESS_SECRET}`)
- `k8s/coder-proxy.yml` — defines `Deployment/coder-proxy` (`containerPort: 80`, `REDIS_URL`) and `Service/coder-proxy-svc` (`LoadBalancer`, port `8090` -> `targetPort: 80`) in `coder-apps`

Inspect the directory and manifests:

```bash
ls -la k8s/
cat k8s/infra.yml
```

---

## Step 3: Create the KinD Cluster & Verify Cluster Readiness

Create your KinD cluster using `$KIND_CLUSTER_NAME`, verify the context, and inspect node readiness:

```bash
kind create cluster --name "$KIND_CLUSTER_NAME"
kubectl cluster-info --context "kind-${KIND_CLUSTER_NAME}"
kubectl get nodes -o wide
```

---

## Step 4: Build & Load `coder-proxy:latest` into KinD

Build `coder-proxy:latest` from `./proxy` (`Dockerfile`, `package.json`, `index.js`) and load it into `$KIND_CLUSTER_NAME`:

```bash
docker build -t coder-proxy:latest ./proxy
kind load docker-image coder-proxy:latest --name "$KIND_CLUSTER_NAME"
```

---

## Step 5: Apply Kubernetes Manifests (`infra.yml`, `policy.yml`, `runner-pods.yml`, `coder-proxy.yml`)

Apply `k8s/infra.yml` and `k8s/policy.yml` directly. Because `k8s/runner-pods.yml` uses `${MINIO_ACCESS_KEY}` and `${MINIO_ACCESS_SECRET}` in `MC_HOST_minio` (and `kubectl apply` does not expand `${VAR}` automatically), render `k8s/runner-pods.yml` through `envsubst` (or inject via a Kubernetes `Secret` if you prefer not to keep `${...}` in the template). Also ensure `REDIS_URL` in `coder-proxy` matches where Redis is hosted (`redis://redis-server:6379` inside `coder-apps`, or `redis://host.docker.internal:6379` if using host Redis).

```bash
export MINIO_ACCESS_KEY
export MINIO_ACCESS_SECRET="${MINIO_ACCESS_SECRET:-$MINIO_SECRET_KEY}"

kubectl apply -f k8s/infra.yml
kubectl apply -f k8s/policy.yml
envsubst '${MINIO_ACCESS_KEY}${MINIO_ACCESS_SECRET}' < k8s/runner-pods.yml | kubectl apply -f -
kubectl apply -f k8s/coder-proxy.yml

kubectl get all -n coder-apps -o wide
```

---

## Step 6: Expose & Verify `coder-proxy-svc` (`:8090` -> `:80`) and Runner Pods

Because `coder-proxy-svc` is a `LoadBalancer` service on port `8090` (targeting container port `80`), forward port `8090` to your host if your KinD environment does not assign an external LoadBalancer IP automatically, and inspect the runner pod IPs:

```bash
kubectl get pods -n coder-apps -l app=runner -o wide
kubectl port-forward -n coder-apps svc/coder-proxy-svc 8090:8090 &
PF_PID=$!
sleep 2

# Unknown host should return 404 from proxy/index.js ("Preview not found for ...")
curl -i -H "Host: unrouted-test.localhost" [http://127.0.0.1:8090/](http://127.0.0.1:8090/)
```

---

## Step 7: Register Wildcard Host Route Mappings in Redis (`route:<hostname>`)

`proxy/index.js` extracts the `Host` header (stripping `:port` and lowercasing), looks up key `route:<hostname>`, and forwards to `http://<target>` (appending `:5173` if no port is specified). Pick one of the `runner-pool` pod IPs from Step 6 and write a `route:<hostname>` entry to Redis:

```bash
RUNNER_IP=$(kubectl get pods -n coder-apps -l app=runner -o jsonpath='{.items[0].status.podIP}')
TEST_HOST="demo-workspace.localhost"

# Write route:<hostname> into Redis (inside coder-apps redis-server or host Redis on :6379)
kubectl exec -n coder-apps deploy/redis-server -- redis-cli SET "route:${TEST_HOST}" "${RUNNER_IP}:5173"
kubectl exec -n coder-apps deploy/redis-server -- redis-cli GET "route:${TEST_HOST}"
kubectl exec -n coder-apps deploy/redis-server -- redis-cli KEYS "route:*"
```

---

## Step 8: Test Proxying Through `coder-proxy` (`Host` Header Routing)

Send a request to `http://127.0.0.1:8090` with `-H "Host: demo-workspace.localhost"` so `proxy/index.js` resolves `route:demo-workspace.localhost` -> `http://${RUNNER_IP}:5173`:

```bash
curl -i -H "Host: demo-workspace.localhost" [http://127.0.0.1:8090/](http://127.0.0.1:8090/)
```

*(If running `proxy/index.js` directly on your host for local debugging instead of inside KinD, set `PORT=8090` and `REDIS_URL=redis://127.0.0.1:6379` before running `node index.js`.)*

---

## Step 9: Configure Frontend (`.env.local`) & Host-Based Proxy Helper (`src/lib/proxyClient.ts`)

`proxy/index.js` resolves routes strictly from the incoming HTTP `Host` header (`route:<hostname>`), not a custom header. Point your Vite / `npm` frontend at the proxy (`VITE_PROXY_URL`) and request the workspace hostname/origin so the browser sends that host in the `Host` header:

```bash
cat <<'EOF' > .env.local
VITE_PROXY_URL=http://localhost:8090
EOF

mkdir -p src/lib

cat <<'EOF' > src/lib/proxyClient.ts
export async function callRunnerViaProxy(
  routeHost: string,
  path: string,
  init?: RequestInit
): Promise<Response> {
  const fallbackBase = import.meta.env.VITE_PROXY_URL ?? "http://localhost:8090";
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;

  // `proxy/index.js` reads `request.headers.host` (`route:<hostname>`).
  // Ensure `routeHost` (e.g. `demo-workspace.localhost:8090`) resolves to the proxy.
  const origin = routeHost ? `http://${routeHost}` : fallbackBase;

  const response = await fetch(`${origin}${normalizedPath}`, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  });

  if (!response.ok) {
    throw new Error(`Proxy request failed: ${response.status} ${response.statusText}`);
  }

  return response;
}
EOF
```

---

## Step 10: Verify Logs Across `coder-proxy` and `runner-pool`

Tail logs for `coder-proxy` and `runner-pool` in `coder-apps` while sending test traffic:

```bash
kubectl logs -f -n coder-apps deployment/coder-proxy -c proxy
# In another terminal:
kubectl logs -f -n coder-apps deployment/runner-pool -c runner
kubectl logs -f -n coder-apps deployment/runner-pool -c syncer
```

---

## Step 11: Cleanup Commands

Remove Redis test keys, stop any background `port-forward` process (`kill "${PF_PID:-}" 2>/dev/null || true`), delete `coder-apps` resources via `k8s/*.yml`, and delete the KinD cluster using `$KIND_CLUSTER_NAME`:

```bash
kill "${PF_PID:-}" 2>/dev/null || true
kubectl exec -n coder-apps deploy/redis-server -- redis-cli DEL "route:demo-workspace.localhost" 2>/dev/null || true

kubectl delete -f k8s/coder-proxy.yml --ignore-not-found
kubectl delete -f k8s/runner-pods.yml --ignore-not-found
kubectl delete -f k8s/policy.yml --ignore-not-found
kubectl delete -f k8s/infra.yml --ignore-not-found

kind delete cluster --name "$KIND_CLUSTER_NAME"
```