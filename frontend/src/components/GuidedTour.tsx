import { useState } from 'react';

interface TourStep {
  title: string;
  badge: string;
  body: string;
  tip?: string;
}

const TOUR_STEPS: TourStep[] = [
  {
    badge: '1 / 5 · Projects',
    title: 'Set Base Path Prefix & Storage',
    body: 'Create a project with a base path prefix like /api/v1. Resource slugs are appended automatically (e.g. /api/v1/users). Choose PERSISTENT (SQLite), EPHEMERAL (in-memory), or HYBRID.',
    tip: 'Tip: Use "Import .mockforge.json" to load a workspace bundle shared by a teammate.',
  },
  {
    badge: '2 / 5 · Resources & Publish',
    title: 'Build Schemas & Publish Snapshot',
    body: 'Define fields on a resource to auto-generate GET, POST, PUT, PATCH, and DELETE routes. Click Publish Snapshot in the workspace header whenever you want changes to go live.',
    tip: 'Tip: You can stop a running project anytime with the Stop Project button.',
  },
  {
    badge: '3 / 5 · Custom & Chaos',
    title: 'Custom Endpoints & Scenarios',
    body: 'Need /auth/login or a custom 402 response? Add a Custom Endpoint with {{uuid}} or {{body.email}} templates. Use Scenarios to inject latency, flaky 500s, empty states, or rate limits.',
  },
  {
    badge: '4 / 5 · Debugging',
    title: 'Live Request Inspector & Replay',
    body: 'Every call to your mock API is captured in the Inspector tab with redacted headers, latency, and response preview. Copy as cURL or Replay any request in one click.',
  },
  {
    badge: '5 / 5 · Portability & Health',
    title: 'Export Bundles, OpenAPI & Monitor',
    body: 'Click Export JSON inside a workspace to download a .mockforge.json file, or OpenAPI 3.0 for Swagger/Postman. Visit Server in the top bar for live JVM memory and uptime.',
  },
];

interface Props {
  open: boolean;
  onClose: () => void;
}

export function GuidedTour({ open, onClose }: Props) {
  const [stepIndex, setStepIndex] = useState(0);

  if (!open) return null;

  const step = TOUR_STEPS[stepIndex];
  const isFirst = stepIndex === 0;
  const isLast = stepIndex === TOUR_STEPS.length - 1;

  const handleClose = () => {
    setStepIndex(0);
    onClose();
  };

  return (
    <div className="tour-backdrop" role="dialog" aria-modal="true" aria-label="MockForge Guided Tour">
      <div className="panel tour-modal">
        <div className="panel-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <img src="/icon.png" alt="" className="card-icon" />
            <span className="meta-chip">{step.badge}</span>
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleClose}>
            Skip
          </button>
        </div>

        <h3 style={{ marginTop: '14px', marginBottom: '8px' }}>{step.title}</h3>
        <p style={{ color: 'var(--ink-secondary)', lineHeight: 1.6 }}>{step.body}</p>

        {step.tip && (
          <div className="panel-subtle" style={{ marginTop: '12px', fontSize: '0.85rem' }}>
            {step.tip}
          </div>
        )}

        <div className="tour-dots" aria-hidden="true">
          {TOUR_STEPS.map((s, idx) => (
            <button
              key={s.badge}
              type="button"
              className={`tour-dot ${idx === stepIndex ? 'active' : ''}`}
              onClick={() => setStepIndex(idx)}
            />
          ))}
        </div>

        <div className="panel-header" style={{ marginTop: '16px' }}>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={isFirst}
            onClick={() => setStepIndex((i) => Math.max(0, i - 1))}
          >
            ← Back
          </button>
          {isLast ? (
            <button type="button" className="btn btn-primary btn-sm" onClick={handleClose}>
              Done
            </button>
          ) : (
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => setStepIndex((i) => Math.min(TOUR_STEPS.length - 1, i + 1))}
            >
              Next →
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
