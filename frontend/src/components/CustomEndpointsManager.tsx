import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { customEndpointsApi, extractErrorMessage } from '@/api/client';
import { RUNTIME_ORIGIN } from '@/api/runtime';
import { CopyButton } from '@/components/CopyButton';
import type { CustomEndpoint, HttpMethod } from '@/types/api';

const HTTP_METHODS: HttpMethod[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'];

interface Props {
  projectId: string;
  basePath: string;
  projectStatus: string;
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

interface TestResult {
  status: number;
  latencyMs: number;
  body: string;
}

export function CustomEndpointsManager({ projectId, basePath, projectStatus, onFeedback }: Props) {
  const queryClient = useQueryClient();

  const [method, setMethod] = useState<HttpMethod>('POST');
  const [path, setPath] = useState('/auth/login');
  const [statusCode, setStatusCode] = useState(200);
  const [delayMs, setDelayMs] = useState(0);
  const [description, setDescription] = useState('');
  const [headersText, setHeadersText] = useState('{\n  "X-MockForge": "custom"\n}');
  const [responseBody, setResponseBody] = useState(
    '{\n  "token": "{{uuid}}",\n  "issuedAt": "{{now}}",\n  "email": "{{body.email}}"\n}',
  );

  // Test panel state
  const [testingEp, setTestingEp] = useState<CustomEndpoint | null>(null);
  const [testPath, setTestPath] = useState('');
  const [testReqBody, setTestReqBody] = useState('{\n  "email": "alice@example.com"\n}');
  const [testResult, setTestResult] = useState<TestResult | null>(null);
  const [testError, setTestError] = useState<string | null>(null);
  const [testRunning, setTestRunning] = useState(false);

  const { data: endpoints = [], isLoading } = useQuery({
    queryKey: ['endpoints', projectId],
    queryFn: () => customEndpointsApi.listByProject(projectId),
  });

  const createMutation = useMutation({
    mutationFn: () => {
      let parsedHeaders: Record<string, string> = {};
      if (headersText.trim()) {
        parsedHeaders = JSON.parse(headersText) as Record<string, string>;
      }
      return customEndpointsApi.create(projectId, {
        method,
        path: path.trim().startsWith('/') ? path.trim() : `/${path.trim()}`,
        statusCode,
        delayMs,
        headers: parsedHeaders,
        responseBody,
        description: description.trim() || undefined,
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['endpoints', projectId] });
      queryClient.invalidateQueries({ queryKey: ['project', projectId] });
      onFeedback('success', 'Custom endpoint created. Publish Snapshot to activate live route.');
      setDescription('');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const toggleMutation = useMutation({
    mutationFn: (ep: CustomEndpoint) =>
      customEndpointsApi.update(ep.id, { enabled: !ep.enabled }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['endpoints', projectId] });
      onFeedback('success', 'Endpoint status updated. Publish Snapshot to apply.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => customEndpointsApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['endpoints', projectId] });
      onFeedback('success', 'Custom endpoint deleted.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const insertToken = (token: string) => {
    setResponseBody((prev) => `${prev}${token}`);
  };

  const openTestPanel = (ep: CustomEndpoint) => {
    setTestingEp(ep);
    setTestPath(`${basePath}${ep.path}`);
    setTestResult(null);
    setTestError(null);
  };

  const runLiveTest = async () => {
    if (!testingEp) return;
    setTestRunning(true);
    setTestError(null);
    setTestResult(null);
    const start = performance.now();
    try {
      const hasBody = testingEp.method !== 'GET' && testingEp.method !== 'DELETE';
      const res = await fetch(`${RUNTIME_ORIGIN}${testPath}`, {
        method: testingEp.method,
        headers: hasBody ? { 'Content-Type': 'application/json' } : undefined,
        body: hasBody && testReqBody.trim() ? testReqBody : undefined,
      });
      const rawText = await res.text();
      let formatted = rawText;
      try {
        formatted = JSON.stringify(JSON.parse(rawText), null, 2);
      } catch {
        // leave plain text as-is
      }
      setTestResult({
        status: res.status,
        latencyMs: Math.round(performance.now() - start),
        body: formatted,
      });
    } catch (err) {
      setTestError(err instanceof Error ? err.message : 'Request failed');
    } finally {
      setTestRunning(false);
    }
  };

  return (
    <div className="page-stack">
      <form
        className="panel form-panel"
        onSubmit={(e) => {
          e.preventDefault();
          try {
            if (headersText.trim()) JSON.parse(headersText);
          } catch {
            onFeedback('error', 'Headers must be valid JSON');
            return;
          }
          createMutation.mutate();
        }}
      >
        <div className="panel-header">
          <div>
            <h3>New Custom Endpoint</h3>
            <p className="muted">
              Define custom routes beyond CRUD, with path params (<code>{'{id}'}</code>) and template variables.
            </p>
          </div>
        </div>

        <div className="form-grid">
          <label className="field">
            <span>HTTP Method</span>
            <select value={method} onChange={(e) => setMethod(e.target.value as HttpMethod)}>
              {HTTP_METHODS.map((m) => (
                <option key={m} value={m}>
                  {m}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Relative Path (appended to {basePath})</span>
            <input
              type="text"
              value={path}
              onChange={(e) => setPath(e.target.value)}
              placeholder="/auth/login or /orders/{id}/approve"
              required
            />
          </label>
          <label className="field">
            <span>Status Code</span>
            <input
              type="number"
              min={100}
              max={599}
              value={statusCode}
              onChange={(e) => setStatusCode(Number(e.target.value))}
            />
          </label>
          <label className="field">
            <span>Delay (ms, 0–10000)</span>
            <input
              type="number"
              min={0}
              max={10000}
              value={delayMs}
              onChange={(e) => setDelayMs(Number(e.target.value))}
            />
          </label>
          <label className="field field-full">
            <span>Description (optional)</span>
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="e.g. Simulate login returning JWT token"
            />
          </label>
          <label className="field field-full">
            <span>Response Headers (JSON)</span>
            <textarea
              rows={3}
              className="mono"
              value={headersText}
              onChange={(e) => setHeadersText(e.target.value)}
            />
          </label>
          <label className="field field-full">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
              <span>Response Body Template</span>
              <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                {['{{uuid}}', '{{now}}', '{{params.id}}', '{{query.q}}', '{{body.email}}'].map((tok) => (
                  <button
                    key={tok}
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => insertToken(tok)}
                  >
                    + {tok}
                  </button>
                ))}
              </div>
            </div>
            <textarea
              rows={6}
              className="mono"
              value={responseBody}
              onChange={(e) => setResponseBody(e.target.value)}
            />
          </label>
        </div>

        <div className="form-actions">
          <button type="submit" className="btn btn-primary" disabled={createMutation.isPending}>
            {createMutation.isPending ? 'Creating...' : '+ Add Custom Endpoint'}
          </button>
        </div>
      </form>

      {/* Endpoints List */}
      <div className="panel">
        <div className="panel-header">
          <h3>Configured Custom Endpoints ({endpoints.length})</h3>
        </div>
        {isLoading ? (
          <p className="muted">Loading endpoints...</p>
        ) : endpoints.length === 0 ? (
          <p className="muted">No custom endpoints yet. Add one above to simulate auth, webhooks, or error responses.</p>
        ) : (
          <div className="endpoint-links">
            {endpoints.map((ep) => {
              const fullUrl = `${RUNTIME_ORIGIN}${basePath}${ep.path}`;
              return (
                <div key={ep.id} className="endpoint-link-row" style={{ flexWrap: 'wrap' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                    <span className={`method-pill method-${ep.method.toLowerCase()}`}>{ep.method}</span>
                    <code>{basePath}{ep.path}</code>
                    <span className="meta-chip">{ep.statusCode}</span>
                    {ep.delayMs > 0 && <span className="meta-chip">{ep.delayMs}ms</span>}
                    {!ep.enabled && <span className="status-badge status-stopped">DISABLED</span>}
                  </div>
                  <div className="inline-actions">
                    <CopyButton value={fullUrl} label="Copy URL" />
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => openTestPanel(ep)}
                    >
                      Test
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={toggleMutation.isPending}
                      onClick={() => toggleMutation.mutate(ep)}
                    >
                      {ep.enabled ? 'Disable' : 'Enable'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      disabled={deleteMutation.isPending}
                      onClick={() => deleteMutation.mutate(ep.id)}
                    >
                      Delete
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Live Test Panel */}
      {testingEp && (
        <div className="panel">
          <div className="panel-header">
            <div>
              <h3>Live Test Panel</h3>
              <p className="muted">
                {projectStatus !== 'RUNNING'
                  ? 'Project is not RUNNING — publish snapshot first to test live routes.'
                  : `Send a live ${testingEp.method} request to the mock server.`}
              </p>
            </div>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setTestingEp(null)}
            >
              Close
            </button>
          </div>

          <div className="form-grid" style={{ marginTop: '12px' }}>
            <label className="field field-full">
              <span>Request URL ({testingEp.method})</span>
              <div style={{ display: 'flex', gap: '8px' }}>
                <input
                  type="text"
                  className="mono"
                  value={testPath}
                  onChange={(e) => setTestPath(e.target.value)}
                />
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={testRunning}
                  onClick={runLiveTest}
                >
                  {testRunning ? 'Sending...' : 'Send Request'}
                </button>
              </div>
            </label>

            {testingEp.method !== 'GET' && testingEp.method !== 'DELETE' && (
              <label className="field field-full">
                <span>Request Body (JSON)</span>
                <textarea
                  rows={4}
                  className="mono"
                  value={testReqBody}
                  onChange={(e) => setTestReqBody(e.target.value)}
                />
              </label>
            )}
          </div>

          {testError && <div className="alert alert-error" style={{ marginTop: '12px' }}>{testError}</div>}

          {testResult && (
            <div style={{ marginTop: '14px' }}>
              <div className="meta-row" style={{ marginBottom: '8px' }}>
                <span className="meta-chip">Status: {testResult.status}</span>
                <span className="meta-chip">Latency: {testResult.latencyMs}ms</span>
              </div>
              <pre
                className="mono"
                style={{
                  background: 'var(--bg-code)',
                  padding: '12px',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-default)',
                  overflowX: 'auto',
                }}
              >
                {testResult.body}
              </pre>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
