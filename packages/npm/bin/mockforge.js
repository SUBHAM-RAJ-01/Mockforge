#!/usr/bin/env node
'use strict';

const { spawn, execSync } = require('child_process');
const fs = require('fs');
const http = require('http');
const https = require('https');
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
  mockforge start [options]
  mockforge --version
  mockforge --help

Options:
  -p, --port <port>     Port to run MockForge on (default: 8080)
  -d, --home <dir>      Data directory for SQLite DB (default: ~/.mockforge/data)
      --jar <path>      Path to local mockforge-backend-${VERSION}.jar
      --docker          Run via Docker instead of local Java 21
      --no-open         Do not open the browser automatically
  -v, --version         Print CLI version
  -h, --help            Show this help message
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
    } else if (a === 'start') {
      opts.command = 'start';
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
    }
  }
  return opts;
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
    // Non-fatal if headless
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
            return reject(new Error(`Download failed with HTTP ${res.statusCode} from ${targetUrl}`));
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

function waitForHealth(port, onReady) {
  const start = Date.now();
  const timer = setInterval(() => {
    if (Date.now() - start > 45000) {
      clearInterval(timer);
      return;
    }
    const req = http.get(`http://localhost:${port}/_mockforge/health`, (res) => {
      if (res.statusCode === 200) {
        clearInterval(timer);
        onReady();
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

async function run() {
  const opts = parseArgs(process.argv);
  if (opts.command === 'help') return printHelp();
  if (opts.command === 'version') return console.log(`mockforge-cli v${VERSION}`);

  const url = `http://localhost:${opts.port}`;

  if (opts.docker) {
    console.log(`Starting MockForge via Docker on ${url}...`);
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
    if (opts.open) waitForHealth(opts.port, () => openBrowser(url));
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
    console.log(`Downloading MockForge v${VERSION} runtime JAR...`);
    await downloadFile(DEFAULT_JAR_URL, jarPath);
    console.log(`Saved to ${jarPath}`);
  }

  fs.mkdirSync(opts.home, { recursive: true });
  console.log(`Starting MockForge v${VERSION} at ${url} (data: ${opts.home})`);

  const child = spawn('java', ['-jar', jarPath], {
    stdio: 'inherit',
    env: {
      ...process.env,
      MOCKFORGE_PORT: String(opts.port),
      MOCKFORGE_HOME: opts.home,
    },
  });

  if (opts.open) {
    waitForHealth(opts.port, () => {
      console.log(`MockForge is ready! Opening ${url}`);
      openBrowser(url);
    });
  }

  const forwardSignal = (sig) => child.kill(sig);
  process.on('SIGINT', forwardSignal);
  process.on('SIGTERM', forwardSignal);
  child.on('exit', (code) => process.exit(code ?? 0));
}

run().catch((err) => {
  console.error(err.message || err);
  process.exit(1);
});
