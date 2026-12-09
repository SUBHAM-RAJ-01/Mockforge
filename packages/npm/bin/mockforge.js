#!/usr/bin/env node
'use strict';

const { spawn, execSync } = require('child_process');
const fs = require('fs');
const http = require('http');
const https = require('https');
const net = require('net');
const os = require('os');
const path = require('path');

const VERSION = '1.0.0';
const DEFAULT_JAR_URL =
  process.env.MOCKFORGE_JAR_URL ||
  `https://github.com/SUBHAM-RAJ-01/Mockforge/releases/download/v${VERSION}/mockforge-backend-${VERSION}.jar`;
const DEFAULT_DOCKER_IMAGE =
  process.env.MOCKFORGE_DOCKER_IMAGE || `ghcr.io/subham-raj-01/mockforge:${VERSION}`;

function printHelp() {
  console.log(`
MockForge CLI v${VERSION} — Local-first API Mocking & Simulation Platform

Usage:
  mockforge [start] [options]   Start the MockForge server (default)
  mockforge status [options]    Check if MockForge is running & show stats
  mockforge --version           Print CLI version
  mockforge --help              Show this help message

Options:
  -p, --port <port>     Port to listen on (default: 8080)
  -d, --home <dir>      SQLite data directory (default: ~/.mockforge/data)
      --jar <path>      Path to local mockforge-backend-${VERSION}.jar
      --docker          Run via Docker instead of local Java 21
      --no-open         Do not open the browser automatically

Examples:
  mockforge start
  mockforge start --port 9090 --no-open
  mockforge status --port 8080
`);
}

function parseArgs(argv) {
  const args = argv.slice(2);
  const opts = {
    command: 'start',
    port: process.env.MOCKFORGE_PORT || '8080',
    home: process.env.MOCKFORGE_HOME || path.join(os.homedir(), '.mockforge', 'data'),
    jar: process.env.MOCKFORGE_JAR || '',
    docker: false,
    open: true,
  };

  for (let i = 0; i < args.length; i++) {
    const a = args[i];
    if (a === '--help' || a === '-h') {
      opts.command = 'help';
    } else if (a === '--version' || a === '-v') {
      opts.command = 'version';
    } else if (a === 'start' || a === 'status') {
      opts.command = a;
    } else if ((a === '--port' || a === '-p') && args[i + 1]) {
      opts.port = args[++i];
    } else if ((a === '--home' || a === '-d') && args[i + 1]) {
      opts.home = args[++i];
    } else if (a === '--jar' && args[i + 1]) {
      opts.jar = args[++i];
    } else if (a === '--docker') {
      opts.docker = true;
    } else if (a === '--no-open') {
      opts.open = false;
    } else {
      console.error(`Unknown option or command: ${a}`);
      printHelp();
      process.exit(1);
    }
  }
  return opts;
}

function isPortInUse(port) {
  return new Promise((resolve) => {
    const tester = net
      .createServer()
      .once('error', () => resolve(true))
      .once('listening', () => tester.close(() => resolve(false)))
      .listen(Number(port), '127.0.0.1');
  });
}

function httpGetJson(url) {
  return new Promise((resolve, reject) => {
    const req = http.get(url, { timeout: 2000 }, (res) => {
      let raw = '';
      res.on('data', (c) => (raw += c));
      res.on('end', () => {
        if (res.statusCode !== 200) return reject(new Error(`HTTP ${res.statusCode}`));
        try {
          resolve(JSON.parse(raw));
        } catch (e) {
          reject(e);
        }
      });
    });
    req.on('error', reject);
    req.on('timeout', () => {
      req.destroy();
      reject(new Error('timeout'));
    });
  });
}

function openBrowser(url) {
  const platform = process.platform;
  try {
    if (platform === 'win32') {
      spawn('cmd', ['/c', 'start', '', url], { detached: true, stdio: 'ignore' }).unref();
    } else if (platform === 'darwin') {
      spawn('open', [url], { detached: true, stdio: 'ignore' }).unref();
    } else {
      spawn('xdg-open', [url], { detached: true, stdio: 'ignore' }).unref();
    }
  } catch {
    // Non-fatal in headless environments
  }
}

function downloadFile(url, dest) {
  return new Promise((resolve, reject) => {
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    const get = (targetUrl, redirects = 0) => {
      if (redirects > 5) return reject(new Error('Too many redirects downloading MockForge JAR'));
      https
        .get(targetUrl, { headers: { 'User-Agent': `mockforge-cli/${VERSION}` } }, (res) => {
          if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
            return get(res.headers.location, redirects + 1);
          }
          if (res.statusCode !== 200) {
            return reject(new Error(`Download failed (HTTP ${res.statusCode}) from ${targetUrl}`));
          }
          const file = fs.createWriteStream(dest);
          res.pipe(file);
          file.on('finish', () => file.close(resolve));
          file.on('error', reject);
        })
        .on('error', reject);
    };
    get(url);
  });
}

function waitForReady(port, shouldOpen) {
  const url = `http://localhost:${port}`;
  const start = Date.now();
  const timer = setInterval(() => {
    if (Date.now() - start > 60000) {
      clearInterval(timer);
      return;
    }
    const req = http.get(`${url}/_mockforge/health`, (res) => {
      if (res.statusCode === 200) {
        clearInterval(timer);
        console.log('');
        console.log(`✓ MockForge v${VERSION} is running!`);
        console.log(`  Dashboard : ${url}`);
        console.log(`  Health    : ${url}/_mockforge/health`);
        console.log(`  Press Ctrl+C to stop`);
        console.log('');
        if (shouldOpen) openBrowser(url);
      }
      res.resume();
    });
    req.on('error', () => {});
  }, 800);
}

function checkJava() {
  try {
    execSync('java -version', { stdio: 'ignore' });
    return true;
  } catch {
    return false;
  }
}

async function runStatus(port) {
  const base = `http://localhost:${port}`;
  try {
    const health = await httpGetJson(`${base}/_mockforge/health`);
    const stats = await httpGetJson(`${base}/_mockforge/v1/monitor/stats`).catch(() => null);
    console.log(`MockForge Status : ${health.status || 'UP'} (${base})`);
    if (stats) {
      const sec = Math.floor((stats.uptimeMs || 0) / 1000);
      console.log(`  Uptime          : ${sec}s`);
      console.log(`  Running Projects: ${stats.runningProjects} / ${stats.totalProjects}`);
      console.log(`  Active Routes   : ${stats.activeSnapshots} snapshot(s)`);
      console.log(`  JVM Heap        : ${stats.heapUsedMb} MB / ${stats.heapMaxMb} MB (${stats.heapPercent}%)`);
    }
  } catch {
    console.log(`MockForge is not running on port ${port}.`);
    console.log(`Start it with: mockforge start --port ${port}`);
    process.exit(1);
  }
}

async function run() {
  const opts = parseArgs(process.argv);
  if (opts.command === 'help') return printHelp();
  if (opts.command === 'version') return console.log(`mockforge-cli v${VERSION}`);
  if (opts.command === 'status') return runStatus(opts.port);

  const url = `http://localhost:${opts.port}`;
  if (await isPortInUse(opts.port)) {
    console.error(`Error: Port ${opts.port} is already in use.`);
    console.error(`Run "mockforge status --port ${opts.port}" or pass "--port <other>".`);
    process.exit(1);
  }

  console.log(`Starting MockForge v${VERSION}...`);
  console.log(`  Mode : ${opts.docker ? 'Docker' : 'Java JAR'}`);
  console.log(`  Port : ${opts.port}`);
  if (!opts.docker) console.log(`  Data : ${opts.home}`);

  if (opts.docker) {
    const child = spawn(
      'docker',
      [
        'run',
        '--rm',
        '-p',
        `${opts.port}:8080`,
        '-v',
        'mockforge-data:/var/lib/mockforge',
        DEFAULT_DOCKER_IMAGE,
      ],
      { stdio: 'inherit' },
    );
    waitForReady(opts.port, opts.open);
    child.on('exit', (code) => process.exit(code ?? 0));
    return;
  }

  if (!checkJava()) {
    console.error('Error: Java 21+ is required (or pass --docker to run in Docker).');
    process.exit(1);
  }

  const cachedJar = path.join(os.homedir(), '.mockforge', `mockforge-backend-${VERSION}.jar`);
  const jarPath = opts.jar || cachedJar;

  if (!fs.existsSync(jarPath)) {
    console.log(`Downloading runtime JAR (${DEFAULT_JAR_URL})...`);
    await downloadFile(DEFAULT_JAR_URL, jarPath);
    console.log(`Cached runtime JAR at ${jarPath}`);
  }

  fs.mkdirSync(opts.home, { recursive: true });
  const child = spawn('java', ['-jar', jarPath], {
    stdio: 'inherit',
    env: {
      ...process.env,
      MOCKFORGE_PORT: String(opts.port),
      MOCKFORGE_HOME: opts.home,
    },
  });

  waitForReady(opts.port, opts.open);

  const forwardSignal = (sig) => child.kill(sig);
  process.on('SIGINT', forwardSignal);
  process.on('SIGTERM', forwardSignal);
  child.on('exit', (code) => process.exit(code ?? 0));
}

run().catch((err) => {
  console.error(err.message || err);
  process.exit(1);
});
