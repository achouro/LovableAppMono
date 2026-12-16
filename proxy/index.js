const http = require('http');
const httpProxy = require('http-proxy');
const Redis = require('ioredis');

const redisUrl = process.env.REDIS_URL || 'redis://redis-service:6379';
const listenPort = Number(process.env.PORT || 80);

const redis = new Redis(redisUrl, {
    maxRetriesPerRequest: null,
    enableReadyCheck: false,
    retryStrategy(times) {
        const delay = Math.min(times * 50, 2000);
        console.log(`Redis connection failed. Retrying in ${delay} ms...`);
        return delay;
    },
});

redis.on('error', (error) => {
    console.error('Redis Client Error:', error.message);
});

redis.on('connect', () => {
    console.log('Connected to Redis Successfully.');
});

const proxy = httpProxy.createProxyServer({
    ws: true,
    xfwd: true,
    changeOrigin: true,
});

// Prevent uncaught proxy errors from crashing the Node process
proxy.on('error', (error, req, resOrSocket) => {
    const host = req?.headers?.host || 'unknown-host';
    console.error(`Proxy Stream Error for ${host}:`, error.message);

    if (resOrSocket && typeof resOrSocket.writeHead === 'function') {
        if (!resOrSocket.headersSent) {
            resOrSocket.writeHead(502, { 'Content-Type': 'text/plain' });
        }
        resOrSocket.end('Vite server unavailable.');
    } else if (resOrSocket && !resOrSocket.destroyed) {
        resOrSocket.destroy();
    }
});

async function getTarget(hostname) {
    if (!hostname) return null;
    try {
        const targetIp = await redis.get(`route:${hostname}`);
        return targetIp || null;
    } catch (error) {
        console.error('Redis Error:', error.message);
        return null;
    }
}

function getTargetUrl(rawTarget) {
    if (!rawTarget) return null;
    if (rawTarget.startsWith('http://') || rawTarget.startsWith('https://')) {
        return rawTarget;
    }
    return rawTarget.includes(':') ? `http://${rawTarget}` : `http://${rawTarget}:5173`;
}

const server = http.createServer(async (request, response) => {
    const rawHost = request.headers.host || '';
    const hostName = rawHost.split(':')[0].toLowerCase();

    const targetIp = await getTarget(hostName);
    if (!targetIp) {
        response.writeHead(404, { 'Content-Type': 'text/plain' });
        return response.end(`Preview not found for ${hostName}`);
    }

    const target = getTargetUrl(targetIp);
    console.log(`HTTP Proxy: ${hostName} -> ${target}${request.url}`);

    proxy.web(request, response, { target });
});

server.on('upgrade', async (request, socket, head) => {
    const rawHost = request.headers.host || '';
    const hostName = rawHost.split(':')[0].toLowerCase();

    const targetIp = await getTarget(hostName);
    if (!targetIp) {
        if (!socket.destroyed) socket.destroy();
        return;
    }

    const target = getTargetUrl(targetIp);
    console.log(`WebSocket Upgrade: ${hostName} -> ${target}`);

    proxy.ws(request, socket, head, { target });
});

server.listen(listenPort, () => {
    console.log(`Wildcard Proxy Active on Port ${listenPort}`);
});