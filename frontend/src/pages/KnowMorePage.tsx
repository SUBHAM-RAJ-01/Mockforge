import { Link } from 'react-router-dom';

export function KnowMorePage() {
  return (
    <div className="page-stack">
      <div className="page-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <img src="/icon.png" alt="MockEnd" className="page-icon" />
            <h2>Know More &amp; Troubleshooting</h2>
          </div>
          <p className="muted">
            How MockEnd works under the hood, in simple technical terms.
          </p>
        </div>
        <Link to="/" className="btn btn-secondary btn-sm">
          ← Back to Projects
        </Link>
      </div>

      {/* Purpose */}
      <div className="panel">
        <h3 style={{ marginBottom: '8px' }}>Why MockEnd?</h3>
        <p style={{ color: 'var(--ink-secondary)', lineHeight: 1.65 }}>
          MockEnd lets frontend and QA engineers spin up realistic REST APIs locally in seconds—without
          writing boilerplate Express/Spring controllers or deploying a backend. Define your resources,
          publish an atomic snapshot, and call real HTTP endpoints immediately on your machine.
        </p>
      </div>

      {/* How it works */}
      <div className="panel">
        <h3 style={{ marginBottom: '12px' }}>How It Works (Two-Plane Architecture)</h3>
        <div className="metric-grid">
          <div className="panel-subtle" style={{ padding: '14px' }}>
            <span className="meta-chip">1 · Design</span>
            <h4 style={{ marginTop: '8px', marginBottom: '6px' }}>Management Plane</h4>
            <p className="muted" style={{ fontSize: '0.88rem', lineHeight: 1.55 }}>
              Projects, resource schemas, relationships, custom endpoints, and scenarios are saved in
              SQLite via <code>/_mockend/v1/*</code>. Draft edits do not affect live routes yet.
            </p>
          </div>
          <div className="panel-subtle" style={{ padding: '14px' }}>
            <span className="meta-chip">2 · Publish</span>
            <h4 style={{ marginTop: '8px', marginBottom: '6px' }}>Immutable Snapshots</h4>
            <p className="muted" style={{ fontSize: '0.88rem', lineHeight: 1.55 }}>
              Clicking <strong>Publish Snapshot</strong> compiles your config into an in-memory{' '}
              <code>RuntimeSnapshot</code> and swaps it atomically. <strong>Stop Project</strong> removes it.
            </p>
          </div>
          <div className="panel-subtle" style={{ padding: '14px' }}>
            <span className="meta-chip">3 · Simulate</span>
            <h4 style={{ marginTop: '8px', marginBottom: '6px' }}>Runtime Pipeline</h4>
            <p className="muted" style={{ fontSize: '0.88rem', lineHeight: 1.55 }}>
              Incoming calls pass through the Bearer Auth Guard, Simulation Engine (delays, 5xx chaos,
              rate limits), Custom Endpoints, and Dynamic CRUD with <code>ETag</code>/<code>If-Match</code>.
            </p>
          </div>
          <div className="panel-subtle" style={{ padding: '14px' }}>
            <span className="meta-chip">4 · Inspect</span>
            <h4 style={{ marginTop: '8px', marginBottom: '6px' }}>Non-Blocking Logs</h4>
            <p className="muted" style={{ fontSize: '0.88rem', lineHeight: 1.55 }}>
              Every API call is queued asynchronously into a bounded buffer with sensitive headers
              redacted, ready to view, copy as cURL, or replay in the <strong>Inspector</strong> tab.
            </p>
          </div>
        </div>
      </div>

      {/* Storage Modes */}
      <div className="panel">
        <h3 style={{ marginBottom: '12px' }}>Storage Modes</h3>
        <table className="info-table">
          <tbody>
            <tr>
              <td><code>PERSISTENT</code></td>
              <td>Records are stored in SQLite (<code>~/.mockend/data/mockend.db</code>) and survive restarts.</td>
            </tr>
            <tr>
              <td><code>EPHEMERAL</code></td>
              <td>Records live only in memory—fast for throwaway tests, cleared when the server restarts.</td>
            </tr>
            <tr>
              <td><code>HYBRID</code></td>
              <td>Combines in-memory speed with SQLite persistence for project data.</td>
            </tr>
          </tbody>
        </table>
      </div>

      {/* Troubleshooting */}
      <div className="panel">
        <h3 style={{ marginBottom: '12px' }}>Troubleshooting</h3>
        <div className="page-stack" style={{ gap: '12px' }}>
          <div className="panel-subtle" style={{ padding: '12px 14px' }}>
            <strong>Getting <code>Resource not specified in path</code> or <code>404 Not Found</code></strong>
            <p className="muted" style={{ marginTop: '4px', fontSize: '0.9rem' }}>
              Make sure your project <strong>Base Path</strong> is only a prefix (e.g. <code>/api/v1</code>),
              not the full endpoint path. Your resource slug is appended automatically (e.g.{' '}
              <code>/api/v1/users</code>). Also confirm the project status is <strong>RUNNING</strong> by
              clicking <strong>Publish Snapshot</strong>.
            </p>
          </div>

          <div className="panel-subtle" style={{ padding: '12px 14px' }}>
            <strong>400 Bad Request when creating resource fields</strong>
            <p className="muted" style={{ marginTop: '4px', fontSize: '0.9rem' }}>
              Field names must start with a letter and contain only letters, numbers, or underscores
              (<code>^[a-zA-Z][a-zA-Z0-9_]*$</code>). Reserved names <code>id</code>,{' '}
              <code>createdAt</code>, and <code>updatedAt</code> are added automatically.
            </p>
          </div>

          <div className="panel-subtle" style={{ padding: '12px 14px' }}>
            <strong>Getting <code>401 Unauthorized</code> on mock API calls</strong>
            <p className="muted" style={{ marginTop: '4px', fontSize: '0.9rem' }}>
              <strong>Bearer Auth Guard</strong> is enabled in <strong>Edit Settings</strong>. Send header{' '}
              <code>Authorization: Bearer &lt;token&gt;</code> matching your configured token (or any non-empty
              Bearer token if left blank).
            </p>
          </div>

          <div className="panel-subtle" style={{ padding: '12px 14px' }}>
            <strong>Port <code>8080</code> is already in use</strong>
            <p className="muted" style={{ marginTop: '4px', fontSize: '0.9rem' }}>
              Run <code>mockend status</code> to see if MockEnd is already running, or launch on another port
              with <code>mockend start --port 9090</code>.
            </p>
          </div>

          <div className="panel-subtle" style={{ padding: '12px 14px' }}>
            <strong>UI shows &ldquo;Cannot reach backend&rdquo;</strong>
            <p className="muted" style={{ marginTop: '4px', fontSize: '0.9rem' }}>
              Verify the Java server is up via <Link to="/server">Server Monitor</Link> or{' '}
              <code>/_mockend/health</code>. If running via CLI, ensure Java 21+ is installed or pass{' '}
              <code>--docker</code>.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
