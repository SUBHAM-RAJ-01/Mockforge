import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, scenariosApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import type { CreateSimulationRuleRequest } from '@/types/api';

interface Props {
  projectId: string;
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

export function ScenariosManager({ projectId, onFeedback }: Props) {
  const queryClient = useQueryClient();

  const [scenarioName, setScenarioName] = useState('');
  const [makeDefault, setMakeDefault] = useState(true);

  // New rule state
  const [selectedScenarioId, setSelectedScenarioId] = useState<string>('');
  const [ruleMethod, setRuleMethod] = useState('*');
  const [pathPattern, setPathPattern] = useState('*');
  const [delayMs, setDelayMs] = useState(0);
  const [jitterMs, setJitterMs] = useState(0);
  const [failureRate, setFailureRate] = useState(0);
  const [failureStatus, setFailureStatus] = useState(500);
  const [rateLimitPerMinute, setRateLimitPerMinute] = useState(0);
  const [emptyCollection, setEmptyCollection] = useState(false);
  const [seed, setSeed] = useState('');

  const { data: scenarios = [], isLoading } = useQuery({
    queryKey: ['scenarios', projectId],
    queryFn: () => scenariosApi.listByProject(projectId),
  });

  const createScenarioMutation = useMutation({
    mutationFn: () =>
      scenariosApi.create(projectId, {
        name: scenarioName.trim(),
        isDefault: makeDefault,
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      setScenarioName('');
      setSelectedScenarioId(created.id);
      onFeedback('success', `Scenario "${created.name}" created. Publish Snapshot if adding new scenarios.`);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const activateMutation = useMutation({
    mutationFn: (id: string) => scenariosApi.activate(id),
    onSuccess: (sc) => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', `Switched active scenario to "${sc.name}".`);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteScenarioMutation = useMutation({
    mutationFn: (id: string) => scenariosApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', 'Scenario deleted.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const addRuleMutation = useMutation({
    mutationFn: (payload: { scenarioId: string; rule: CreateSimulationRuleRequest }) =>
      scenariosApi.addRule(payload.scenarioId, payload.rule),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', 'Simulation rule added. Publish Snapshot to apply new rules.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const toggleRuleMutation = useMutation({
    mutationFn: (ruleId: string) => scenariosApi.toggleRule(ruleId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', 'Rule toggled. Publish Snapshot to apply.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteRuleMutation = useMutation({
    mutationFn: (ruleId: string) => scenariosApi.deleteRule(ruleId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', 'Rule deleted.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const createPreset = async (name: string, rule: CreateSimulationRuleRequest) => {
    try {
      const sc = await scenariosApi.create(projectId, { name, isDefault: false });
      await scenariosApi.addRule(sc.id, rule);
      queryClient.invalidateQueries({ queryKey: ['scenarios', projectId] });
      onFeedback('success', `Preset "${name}" created. Publish Snapshot and click Activate to use it.`);
    } catch (err) {
      onFeedback('error', extractErrorMessage(err));
    }
  };

  const activeTargetId = selectedScenarioId || scenarios[0]?.id || '';

  return (
    <div className="page-stack">
      {/* Quick Presets */}
      <div className="panel">
        <div className="panel-header">
          <div>
            <h3>Simulation &amp; Chaos Scenarios</h3>
            <p className="muted">
              Simulate latency, random failures, rate limits, or empty states. Override per request with{' '}
              <code>X-MockForge-Scenario: &lt;name&gt;</code>.
            </p>
          </div>
        </div>
        <div className="inline-actions" style={{ marginTop: '12px', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => createPreset('slow-network', { delayMs: 600, jitterMs: 250 })}
          >
            + Slow Network (600ms)
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() =>
              createPreset('server-error', { failureRate: 0.25, failureStatus: 500, seed: 42 })
            }
          >
            + Flaky 500 (25%, seeded)
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => createPreset('empty-state', { method: 'GET', emptyCollection: true })}
          >
            + Empty State
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => createPreset('rate-limited', { rateLimitPerMinute: 5 })}
          >
            + Rate Limit (5/min)
          </button>
        </div>
      </div>

      {/* Create Scenario */}
      <form
        className="panel form-panel"
        onSubmit={(e) => {
          e.preventDefault();
          if (!scenarioName.trim()) return;
          createScenarioMutation.mutate();
        }}
      >
        <h4>Create Scenario</h4>
        <div className="form-grid">
          <label className="field">
            <span>Scenario Name</span>
            <input
              type="text"
              value={scenarioName}
              onChange={(e) => setScenarioName(e.target.value)}
              placeholder="e.g. degraded-checkout"
              required
            />
          </label>
          <label className="field" style={{ justifyContent: 'flex-end' }}>
            <span style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <input
                type="checkbox"
                checked={makeDefault}
                onChange={(e) => setMakeDefault(e.target.checked)}
                style={{ width: 'auto' }}
              />
              Set as active default scenario
            </span>
          </label>
        </div>
        <div className="form-actions">
          <button type="submit" className="btn btn-primary btn-sm" disabled={createScenarioMutation.isPending}>
            {createScenarioMutation.isPending ? 'Creating...' : '+ Create Scenario'}
          </button>
        </div>
      </form>

      {/* Add Rule to Scenario */}
      {scenarios.length > 0 && (
        <form
          className="panel form-panel"
          onSubmit={(e) => {
            e.preventDefault();
            if (!activeTargetId) return;
            addRuleMutation.mutate({
              scenarioId: activeTargetId,
              rule: {
                method: ruleMethod,
                pathPattern: pathPattern.trim() || '*',
                delayMs,
                jitterMs,
                failureRate,
                failureStatus,
                rateLimitPerMinute,
                emptyCollection,
                seed: seed.trim() ? Number(seed) : undefined,
              },
            });
          }}
        >
          <h4>Add Simulation Rule</h4>
          <div className="form-grid">
            <label className="field">
              <span>Target Scenario</span>
              <select
                value={activeTargetId}
                onChange={(e) => setSelectedScenarioId(e.target.value)}
              >
                {scenarios.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>Method</span>
              <select value={ruleMethod} onChange={(e) => setRuleMethod(e.target.value)}>
                {['*', 'GET', 'POST', 'PUT', 'PATCH', 'DELETE'].map((m) => (
                  <option key={m} value={m}>
                    {m}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>Path Pattern (* or /users*)</span>
              <input
                type="text"
                value={pathPattern}
                onChange={(e) => setPathPattern(e.target.value)}
              />
            </label>
            <label className="field">
              <span>Fixed Delay (ms)</span>
              <input
                type="number"
                min={0}
                max={10000}
                value={delayMs}
                onChange={(e) => setDelayMs(Number(e.target.value))}
              />
            </label>
            <label className="field">
              <span>Random Jitter (ms)</span>
              <input
                type="number"
                min={0}
                max={10000}
                value={jitterMs}
                onChange={(e) => setJitterMs(Number(e.target.value))}
              />
            </label>
            <label className="field">
              <span>Failure Rate (0.0 – 1.0)</span>
              <input
                type="number"
                step="0.05"
                min={0}
                max={1}
                value={failureRate}
                onChange={(e) => setFailureRate(Number(e.target.value))}
              />
            </label>
            <label className="field">
              <span>Failure Status Code</span>
              <input
                type="number"
                min={400}
                max={599}
                value={failureStatus}
                onChange={(e) => setFailureStatus(Number(e.target.value))}
              />
            </label>
            <label className="field">
              <span>Rate Limit (req / min, 0 = off)</span>
              <input
                type="number"
                min={0}
                value={rateLimitPerMinute}
                onChange={(e) => setRateLimitPerMinute(Number(e.target.value))}
              />
            </label>
            <label className="field">
              <span>Random Seed (optional)</span>
              <input
                type="number"
                value={seed}
                onChange={(e) => setSeed(e.target.value)}
                placeholder="e.g. 42 for reproducible chaos"
              />
            </label>
            <label className="field" style={{ justifyContent: 'flex-end' }}>
              <span style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <input
                  type="checkbox"
                  checked={emptyCollection}
                  onChange={(e) => setEmptyCollection(e.target.checked)}
                  style={{ width: 'auto' }}
                />
                Force Empty Collection (GET)
              </span>
            </label>
          </div>
          <div className="form-actions">
            <button type="submit" className="btn btn-primary btn-sm" disabled={addRuleMutation.isPending}>
              {addRuleMutation.isPending ? 'Adding...' : '+ Add Rule'}
            </button>
          </div>
        </form>
      )}

      {/* Scenarios List */}
      <div className="panel">
        <h3 style={{ marginBottom: '12px' }}>Scenarios ({scenarios.length})</h3>
        {isLoading ? (
          <p className="muted">Loading scenarios...</p>
        ) : scenarios.length === 0 ? (
          <p className="muted">No scenarios yet. Use a preset above or create a custom scenario.</p>
        ) : (
          <div className="page-stack" style={{ gap: '12px' }}>
            {scenarios.map((sc) => (
              <div
                key={sc.id}
                style={{
                  padding: '14px',
                  border: '1px solid var(--border-default)',
                  borderRadius: 'var(--radius-md)',
                  background: 'var(--bg-subtle)',
                }}
              >
                <div className="panel-header" style={{ marginBottom: '10px' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                    <strong>{sc.name}</strong>
                    {sc.isDefault && <span className="status-badge status-running">ACTIVE</span>}
                    <CopyButton value={`X-MockForge-Scenario: ${sc.name}`} label="Copy Header" />
                  </div>
                  <div className="inline-actions">
                    {!sc.isDefault && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        disabled={activateMutation.isPending}
                        onClick={() => activateMutation.mutate(sc.id)}
                      >
                        Activate
                      </button>
                    )}
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      disabled={deleteScenarioMutation.isPending}
                      onClick={() => deleteScenarioMutation.mutate(sc.id)}
                    >
                      Delete
                    </button>
                  </div>
                </div>

                {sc.rules.length === 0 ? (
                  <p className="muted" style={{ fontSize: '0.85rem' }}>
                    No rules configured (passes all requests through normally).
                  </p>
                ) : (
                  <div className="endpoint-links">
                    {sc.rules.map((r) => (
                      <div key={r.id} className="endpoint-link-row" style={{ flexWrap: 'wrap' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                          <code>{r.method} {r.pathPattern}</code>
                          {r.delayMs > 0 && <span className="meta-chip">{r.delayMs}ms delay</span>}
                          {r.jitterMs > 0 && <span className="meta-chip">±{r.jitterMs}ms jitter</span>}
                          {r.failureRate > 0 && (
                            <span className="meta-chip">
                              {Math.round(r.failureRate * 100)}% → {r.failureStatus}
                            </span>
                          )}
                          {r.rateLimitPerMinute > 0 && (
                            <span className="meta-chip">{r.rateLimitPerMinute} req/min</span>
                          )}
                          {r.emptyCollection && <span className="meta-chip">Empty GET</span>}
                          {!r.enabled && <span className="status-badge status-stopped">DISABLED</span>}
                        </div>
                        <div className="inline-actions">
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => toggleRuleMutation.mutate(r.id)}
                          >
                            {r.enabled ? 'Disable' : 'Enable'}
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger btn-sm"
                            onClick={() => deleteRuleMutation.mutate(r.id)}
                          >
                            Remove
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
