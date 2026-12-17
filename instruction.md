# KinD Cluster & Redis Reverse Proxy Complete Setup Guide (`instruction.md`)

A single, complete setup file containing all step-by-step instructions and shell commands to spin up a **KinD** (`Kubernetes in Docker`) cluster, deploy **runner/syncer** pods, register dynamic routes in **Redis**, configure the **reverse proxy**, and route calls from your host-running frontend (`npm`) through the reverse proxy to the pods inside KinD.

Starting state assumed on your host machine:
- Frontend app (`npm`) running
- Spring Boot / Spring AI backend running
- PostgreSQL with `pgvector` running
- MinIO running
- Redis running

---

## System Architecture

```text
+-----------------------------------------------------------------------------------+
| Host Machine                                                                      |
|                                                                                   |
|  [Frontend (npm / Sandpack)] ---> [Reverse Proxy :8090] ---> [Redis :6379]        |
|           |                               |                  (Route Lookup)       |
|           +------> [Spring Boot / Spring AI Monolith :8080] ----+                 |
|                           |                       |              |                |
|                           v                       v              |                |
|                  [PostgreSQL + pgvector]   [MinIO :9000]         |                |
+---------------------------------------------------|--------------+----------------+
                                                    | Port Mapping (8088 -> 30080)
                                                    v
+-----------------------------------------------------------------------------------+
| KinD Cluster (forge-kind)                                                         |
| Namespace: forge-runners                                                          |
|                                                                                   |
|  [Service: runner-syncer-svc :8081 (NodePort 30080)] ---> [Pod: runner-syncer]  |
|                                                               |                   |
|                                                               +---> host.docker.internal
|                                                                     (MinIO / PG)  |
+-----------------------------------------------------------------------------------+

## Step 1: Verify Host Prerequisites & Running Local Services

Run these checks to verify your CLI tools (`docker`, `kind`, `kubectl`, `redis-cli`) and your local host services (PostgreSQL on `:5432`, MinIO on `:9000`, and Redis on `:6379`) are up and reachable:

```bash
docker --version
kind --version
kubectl --version
redis-cli --version

pg_isready -h localhost -p 5432
curl -sf http://localhost:9000/minio/health/live && echo "MinIO OK"
redis-cli -h localhost -p 6379 PING

```

## Step 2 : Use Your Existing KinD Config in k8s/

Create infra/kind/kind-config.yaml with port mapping between host port 8088 and KinD control-plane node port 30080:
 
Instead of creating infra/kind/kind-config.yaml, use your existing k8s/infra.yml (if it defines your KinD cluster or cluster-side infrastructure) and verify or update its port mappings so host traffic reaches your exposed proxy/runner ports:
```bash
ls -la k8s/
cat k8s/infra.yml
```



## Step 3: Create the KinD Cluster & Verify Cluster Readiness

Spin up the forge-kind cluster, verify the kubectl context, and inspect node status:

```bash
kind create cluster --name forge-kind --config infra/kind/kind-config.yaml
kubectl cluster-info --context kind-forge-kind
kubectl get nodes -o wide
```

## Step 4 : Apply Your Existing Kubernetes Manifests from k8s/

Instead of creating a new infra/k8s/runner-syncer.yaml file, use the existing manifests in k8s/:

k8s/infra.yml — base cluster / infrastructure resources
k8s/policy.yml — network / security / RBAC policies
k8s/runner-pods.yml — runner/syncer pod/deployment/service definitions
k8s/coder-proxy.yml — in-cluster proxy or routing resources (if applicable)

Inspect and apply them in order:

```bash
kubectl apply -f k8s/infra.yml
kubectl apply -f k8s/policy.yml
kubectl apply -f k8s/runner-pods.yml
kubectl apply -f k8s/coder-proxy.yml
```

## Step 5: Load the Runner/Syncer Docker Image into KinD & Apply Manifests

Build the Docker image from your Spring backend's proxy/ folder (proxy/Dockerfile, proxy/package.json, proxy/index.js) and load it into your KinD cluster alongside any local runner image:

```bash
docker build -t coder-proxy:latest ./proxy
kind load docker-image coder-proxy:latest --name <your-kind-cluster-name>
# If building/loading a local runner image as well:
# kind load docker-image <your-runner-image>:latest --name <your-kind-cluster-name>

kubectl get pods,svc -A

```

## Step 6: Verify Direct Reachability to the Runner/Syncer Service
Verify direct connectivity to the runner-syncer service via the mapped port http://127.0.0.1:8088 (or via kubectl port-forward if testing a ClusterIP/port-forward directly):

```bash
curl -i [http://127.0.0.1:8088/health](http://127.0.0.1:8088/health)

# Optional alternative via port-forward:
# kubectl port-forward -n forge-runners svc/runner-syncer-svc 18081:8081
# curl -i [http://127.0.0.1:18081/health](http://127.0.0.1:18081/health)
```


## Step 7: Register Dynamic Route Mappings in Redis
Write a route entry in Redis mapping proxy:route:<route-id> to the upstream target URL, then verify with GET and KEYS:

```bash
redis-cli -h localhost -p 6379 SET "proxy:route:demo-workspace" "[http://127.0.0.1:8088](http://127.0.0.1:8088)"
redis-cli -h localhost -p 6379 GET "proxy:route:demo-workspace"
redis-cli -h localhost -p 6379 KEYS "proxy:route:*"
```


## Step 8 (Updated): Start & Verify the Proxy from proxy/index.js
Run the proxy defined in proxy/package.json and proxy/index.js (with Redis environment variables set) rather than using a generic placeholder proxy

Then test a request against the port proxy/index.js listens on and the route format proxy/index.js expects

```bash
cd proxy
npm install
export REDIS_HOST=127.0.0.1
export REDIS_PORT=6379
# Add any other env vars read by proxy/index.js (e.g., PORT, PROXY_PORT, REDIS_PREFIX)
node index.js

curl -i http://localhost:<PROXY_PORT>/proxy/demo-workspace/health
```

## Step 9: Configure Frontend (npm App) Environment Variables
Create .env.local in your frontend app so requests target the reverse proxy:
```bash
cat <<'EOF' > .env.local
VITE_PROXY_URL=http://localhost:8090
EOF
```

## Step 10: Create the Frontend Proxy Helper & Start the npm Dev Server
Create src/lib/proxyClient.ts to route requests through /proxy/{routeId}/... and run your frontend dev server:
```bash
mkdir -p src/lib

cat <<'EOF' > src/lib/proxyClient.ts
export async function callRunnerViaProxy(
  routeId: string,
  path: string,
  init?: RequestInit
): Promise<Response> {
  const proxyBase = import.meta.env.VITE_PROXY_URL ?? "http://localhost:8090";
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;

  const response = await fetch(
    `${proxyBase}/proxy/${encodeURIComponent(routeId)}${normalizedPath}`,
    {
      ...init,
      headers: {
        "Content-Type": "application/json",
        ...(init?.headers ?? {}),
      },
    }
  );

  if (!response.ok) {
    throw new Error(`Proxy request failed: ${response.status} ${response.statusText}`);
  }

  return response;
}
EOF

npm run dev
```

## Step 11 (Updated): Verify Logs Across proxy/index.js and k8s/runner-pods.yml
Check both the proxy/index.js console output and the pods created by k8s/runner-pods.yml when triggering a request from the npm frontend:
Trigger the call from the frontend (npm app) through the reverse proxy and tail the runner-syncer pod logs to verify the request reached the pod:

```bash
kubectl get pods -A
kubectl logs -f -n <runner-namespace> <runner-pod-or-deployment-name>
```

## Step 12: Cleanup Commands (Optional), Tear Down Using k8s/ Manifests
Clean up resources using your k8s/ files (k8s/coder-proxy.yml, k8s/runner-pods.yml, k8s/policy.yml, k8s/infra.yml) and delete your KinD cluster:
```bash
redis-cli -h localhost -p 6379 DEL "proxy:route:demo-workspace"
kubectl delete -f k8s/coder-proxy.yml --ignore-not-found
kubectl delete -f k8s/runner-pods.yml --ignore-not-found
kubectl delete -f k8s/policy.yml --ignore-not-found
kubectl delete -f k8s/infra.yml --ignore-not-found
kind delete cluster --name <your-kind-cluster-name>
```