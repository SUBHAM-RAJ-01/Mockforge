import { useQuery } from '@tanstack/react-query';
import { monitoringApi } from '@/api/client';
import { RUNTIME_ORIGIN } from '@/api/runtime';

function formatUptime(ms: number): string {
  const totalSec = Math.floor(ms / 1000);
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  if (h > 0) return `${h}h ${m}m ${s}s`;
  if (m > 0) return `${m}m ${s}s`;
  return `${s}s`;
}

function HeapBar({ percent }: { percent: number }) {
  const color =
    percent > 85 ? 'var(--accent-danger)' : percent > 65 ? 'var(--accent-warn)' : 'var(--accent-primary)';
  return (
    <div className="progress-bar-track">
      <div className="progress-bar-fill" style={{ width: `${percent}%`, background: color }} />
    </div>
  );
}

export function ServerPage() {
  const { data: stats, isLoading: statsLoading, error: statsError } = useQuery({
    queryKey: ['monitor-stats'],
    queryFn: monitoringApi.getStats,
    refetchInterval: 5000,
  });

  const { data: health } = useQuery({
    queryKey: ['monitor-health'],
    queryFn: monitoringApi.getHealth,
    refetchInterval: 10000,
  });

  return (
    <div className="page-stack">
      <div className="page-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <img src="/icon.png" alt="MockForge" className="page-icon" />
            <h2>Server Monitor</h2>
          </div>
          <p className="muted">Live JVM &amp; runtime metrics — refreshes every 5 seconds.</p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span className={`status-dot ${health?.status === 'UP' ? 'dot-up' : 'dot-down'}`} />
          <span className="muted" style={{ fontSize: '13px' }}>
            {health ? health.status : 'Connecting…'}
          </span>
        </div>
      </div>

      {statsLoading && <div className="panel">Loading metrics…</div>}
      {statsError && (
        <div className="alert alert-error">
          Cannot reach backend. Is the server running at {RUNTIME_ORIGIN}?
        </div>
      )}

      {stats && (
        <>
          {/* Heap */}
          <div className="panel">
            <h4 style={{ marginBottom: '12px' }}>JVM Heap Memory</h4>
            <HeapBar percent={stats.heapPercent} />
            <div className="metric-row" style={{ marginTop: '10px' }}>
              <span className="muted">Used</span>
              <span className="metric-value">{stats.heapUsedMb} MB</span>
              <span className="muted" style={{ marginLeft: '16px' }}>Max</span>
              <span className="metric-value">{stats.heapMaxMb} MB</span>
              <span className="muted" style={{ marginLeft: '16px' }}>Load</span>
              <span
                className="metric-value"
                style={{
                  color:
                    stats.heapPercent > 85
                      ? 'var(--accent-danger)'
                      : stats.heapPercent > 65
                        ? 'var(--accent-warn)'
                        : 'var(--accent-primary)',
                }}
              >
                {stats.heapPercent}%
              </span>
            </div>
          </div>

          {/* Metric cards grid */}
          <div className="metric-grid">
            <div className="panel metric-card">
              <span className="metric-num">{formatUptime(stats.uptimeMs)}</span>
              <span className="metric-label">Uptime</span>
            </div>
            <div className="panel metric-card">
              <span className="metric-num" style={{ color: 'var(--accent-success)' }}>
                {stats.runningProjects}
              </span>
              <span className="metric-label">Running Projects</span>
            </div>
            <div className="panel metric-card">
              <span className="metric-num">{stats.totalProjects}</span>
              <span className="metric-label">Total Projects</span>
            </div>
            <div className="panel metric-card">
              <span className="metric-num">{stats.activeSnapshots}</span>
              <span className="metric-label">Active Routes (Snapshots)</span>
            </div>
            <div className="panel metric-card">
              <span className="metric-num">{stats.totalResources}</span>
              <span className="metric-label">Total Resources</span>
            </div>
            <div className="panel metric-card">
              <span className="metric-num">{stats.totalRecords}</span>
              <span className="metric-label">Total Records</span>
            </div>
          </div>

          {/* System info */}
          <div className="panel">
            <h4 style={{ marginBottom: '12px' }}>System Info</h4>
            <table className="info-table">
              <tbody>
                <tr>
                  <td className="muted">Java Version</td>
                  <td><code>{stats.javaVersion}</code></td>
                </tr>
                <tr>
                  <td className="muted">Available CPUs</td>
                  <td><code>{stats.availableProcessors}</code></td>
                </tr>
                <tr>
                  <td className="muted">Health Status</td>
                  <td>
                    <span className={`status-badge status-${health?.status === 'UP' ? 'running' : 'stopped'}`}>
                      {health?.status ?? '…'}
                    </span>
                  </td>
                </tr>
                <tr>
                  <td className="muted">Management Base</td>
                  <td><code>{RUNTIME_ORIGIN}/_mockforge</code></td>
                </tr>
              </tbody>
            </table>
          </div>

          {/* Quick health links */}
          <div className="panel">
            <h4 style={{ marginBottom: '12px' }}>Management Endpoints</h4>
            <div className="endpoint-links">
              {[
                { label: 'Health', path: '/_mockforge/health' },
                { label: 'Ready', path: '/_mockforge/ready' },
                { label: 'Diagnostics', path: '/_mockforge/diagnostics' },
              ].map(({ path }) => (
                <div key={path} className="endpoint-link-row">
                  <code>GET {path}</code>
                  <a
                    href={`${RUNTIME_ORIGIN}${path}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="btn btn-secondary btn-sm"
                  >
                    Open ↗
                  </a>
                </div>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  );
}
