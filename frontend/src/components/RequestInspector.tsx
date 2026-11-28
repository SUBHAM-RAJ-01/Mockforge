import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, inspectorApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import type { RequestLog } from '@/types/api';

const RUNTIME_ORIGIN = 'http://localhost:8080';

interface Props {
  projectId: string;
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

function buildCurl(log: RequestLog): string {
  const url = `${RUNTIME_ORIGIN}${log.path}${log.query ? `?${log.query}` : ''}`;
  const parts = [`curl -X ${log.method} "${url}"`];
  if (log.scenario) {
    parts.push(`-H "X-MockForge-Scenario: ${log.scenario}"`);
  }
  if (log.requestBody) {
    parts.push(`-H "Content-Type: application/json"`);
    parts.push(`-d '${log.requestBody}'`);
  }
  return parts.join(' ');
}

function statusClass(status: number): string {
  if (status >= 500) return 'status-stopped';
  if (status >= 400) return 'btn-warning';
  return 'status-running';
}

export function RequestInspector({ projectId, onFeedback }: Props) {
  const queryClient = useQueryClient();

  const [methodFilter, setMethodFilter] = useState('');
  const [search, setSearch] = useState('');
  const [autoRefresh, setAutoRefresh] = useState(true);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [replaying, setReplaying] = useState(false);

  const { data: logs = [], isLoading, refetch } = useQuery({
    queryKey: ['inspector-logs', projectId, methodFilter, search],
    queryFn: () =>
      inspectorApi.listLogs(projectId, {
        limit: 100,
        method: methodFilter || undefined,
        search: search.trim() || undefined,
      }),
    refetchInterval: autoRefresh ? 3000 : false,
  });

  const clearMutation = useMutation({
    mutationFn: () => inspectorApi.clearLogs(projectId),
    onSuccess: () => {
      setSelectedId(null);
      queryClient.invalidateQueries({ queryKey: ['inspector-logs', projectId] });
      onFeedback('success', 'Request logs cleared.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const selectedLog = logs.find((l) => l.id === selectedId) ?? null;

  const handleReplay = async (log: RequestLog) => {
    setReplaying(true);
    try {
      const url = `${RUNTIME_ORIGIN}${log.path}${log.query ? `?${log.query}` : ''}`;
      const headers: Record<string, string> = {};
      if (log.scenario) {
        headers['X-MockForge-Scenario'] = log.scenario;
      }
      if (log.requestBody) {
        headers['Content-Type'] = 'application/json';
      }
      const res = await fetch(url, {
        method: log.method,
        headers,
        body: log.method !== 'GET' && log.method !== 'DELETE' ? log.requestBody ?? undefined : undefined,
      });
      onFeedback('success', `Replayed ${log.method} ${log.path} → HTTP ${res.status}`);
      await refetch();
    } catch (err) {
      onFeedback('error', err instanceof Error ? err.message : 'Replay failed');
    } finally {
      setReplaying(false);
    }
  };

  return (
    <div className="page-stack">
      {/* Toolbar */}
      <div className="panel">
        <div className="panel-header" style={{ flexWrap: 'wrap', gap: '12px' }}>
          <div>
            <h3>Request Inspector</h3>
            <p className="muted">
              Live request stream with redacted headers, latency, cURL export, and one-click replay.
            </p>
          </div>
          <div className="inline-actions" style={{ flexWrap: 'wrap' }}>
            <label style={{ display: 'flex', alignItems: 'center', gap: '6px', fontSize: '0.85rem' }}>
              <input
                type="checkbox"
                checked={autoRefresh}
                onChange={(e) => setAutoRefresh(e.target.checked)}
              />
              Live (3s)
            </label>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => refetch()}>
              Refresh
            </button>
            <button
              type="button"
              className="btn btn-danger btn-sm"
              disabled={clearMutation.isPending}
              onClick={() => clearMutation.mutate()}
            >
              Clear Logs
            </button>
          </div>
        </div>

        <div className="form-grid" style={{ marginTop: '14px' }}>
          <label className="field">
            <span>Filter Method</span>
            <select value={methodFilter} onChange={(e) => setMethodFilter(e.target.value)}>
              <option value="">ALL</option>
              {['GET', 'POST', 'PUT', 'PATCH', 'DELETE'].map((m) => (
                <option key={m} value={m}>
                  {m}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Search Path or Status</span>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="/users or 500"
            />
          </label>
        </div>
      </div>

      {/* Logs Timeline */}
      <div className="panel">
        {isLoading ? (
          <p className="muted">Loading request logs...</p>
        ) : logs.length === 0 ? (
          <p className="muted">
            No captured requests yet. Call any published route under this project to see it here.
          </p>
        ) : (
          <div className="endpoint-links">
            {logs.map((log) => (
              <div
                key={log.id}
                className="endpoint-link-row"
                style={{
                  cursor: 'pointer',
                  flexWrap: 'wrap',
                  borderColor: selectedId === log.id ? 'var(--accent-primary)' : undefined,
                }}
                onClick={() => setSelectedId((prev) => (prev === log.id ? null : log.id))}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                  <span className={`method-pill method-${log.method.toLowerCase()}`}>{log.method}</span>
                  <code>
                    {log.path}
                    {log.query ? `?${log.query}` : ''}
                  </code>
                  <span className={`status-badge ${statusClass(log.status)}`}>{log.status}</span>
                  <span className="meta-chip">{log.durationMs}ms</span>
                  {log.scenario && <span className="meta-chip">scenario: {log.scenario}</span>}
                </div>
                <span className="muted" style={{ fontSize: '0.8rem' }}>
                  {new Date(log.createdAt).toLocaleTimeString()}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Detail Panel */}
      {selectedLog && (
        <div className="panel">
          <div className="panel-header" style={{ flexWrap: 'wrap', gap: '10px' }}>
            <div>
              <h4>
                {selectedLog.method} {selectedLog.path}
              </h4>
              <p className="muted">Request ID: {selectedLog.requestId}</p>
            </div>
            <div className="inline-actions">
              <CopyButton value={buildCurl(selectedLog)} label="Copy cURL" />
              <button
                type="button"
                className="btn btn-primary btn-sm"
                disabled={replaying}
                onClick={() => handleReplay(selectedLog)}
              >
                {replaying ? 'Replaying...' : '↻ Replay Request'}
              </button>
            </div>
          </div>

          <div className="page-stack" style={{ marginTop: '14px', gap: '12px' }}>
            <div>
              <strong>Headers</strong>
              <pre
                className="mono"
                style={{
                  marginTop: '6px',
                  background: 'var(--bg-code)',
                  padding: '10px',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-default)',
                  overflowX: 'auto',
                  fontSize: '0.82rem',
                }}
              >
                {JSON.stringify(selectedLog.headers, null, 2)}
              </pre>
            </div>

            {selectedLog.requestBody && (
              <div>
                <strong>Request Body</strong>
                <pre
                  className="mono"
                  style={{
                    marginTop: '6px',
                    background: 'var(--bg-code)',
                    padding: '10px',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--border-default)',
                    overflowX: 'auto',
                    fontSize: '0.82rem',
                  }}
                >
                  {selectedLog.requestBody}
                </pre>
              </div>
            )}

            {selectedLog.responsePreview && (
              <div>
                <strong>Response Preview</strong>
                <pre
                  className="mono"
                  style={{
                    marginTop: '6px',
                    background: 'var(--bg-code)',
                    padding: '10px',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--border-default)',
                    overflowX: 'auto',
                    fontSize: '0.82rem',
                  }}
                >
                  {selectedLog.responsePreview}
                </pre>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
