import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, projectsApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import type { CreateProjectRequest, StorageMode } from '@/types/api';

const RUNTIME_ORIGIN = 'http://localhost:8080';

export function ProjectsPage() {
  const queryClient = useQueryClient();
  const [showForm, setShowForm] = useState(false);
  const [name, setName] = useState('');
  const [basePath, setBasePath] = useState('/api');
  const [storageMode, setStorageMode] = useState<StorageMode>('PERSISTENT');
  const [description, setDescription] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const importMutation = useMutation({
    mutationFn: (bundle: Record<string, unknown>) => projectsApi.importBundle(bundle),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['projects'] });
      setFormError(null);
    },
    onError: (err) => setFormError(extractErrorMessage(err)),
  });

  const handleImportFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      const json = JSON.parse(text) as Record<string, unknown>;
      importMutation.mutate(json);
    } catch {
      setFormError('Invalid .mockforge.json file');
    } finally {
      e.target.value = '';
    }
  };

  const { data: projects = [], isLoading, error } = useQuery({
    queryKey: ['projects'],
    queryFn: projectsApi.list,
  });

  const createMutation = useMutation({
    mutationFn: (payload: CreateProjectRequest) => projectsApi.create(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['projects'] });
      setName('');
      setBasePath('/api');
      setStorageMode('PERSISTENT');
      setDescription('');
      setFormError(null);
      setShowForm(false);
    },
    onError: (err) => setFormError(extractErrorMessage(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => projectsApi.delete(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['projects'] }),
  });

  const stopMutation = useMutation({
    mutationFn: (id: string) => projectsApi.stop(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['projects'] }),
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) {
      setFormError('Project name is required');
      return;
    }
    setFormError(null);
    createMutation.mutate({
      name: name.trim(),
      basePath: basePath.trim() || '/api',
      storageMode,
      description: description.trim() || undefined,
    });
  };

  return (
    <div className="page-stack">
      <div className="page-header">
        <div>
          <h2>Projects</h2>
          <p className="muted">Local mock API workspaces, schemas, and active endpoints.</p>
        </div>
        <div className="inline-actions">
          <input
            ref={fileInputRef}
            type="file"
            accept=".json,.mockforge.json"
            style={{ display: 'none' }}
            onChange={handleImportFile}
          />
          <button
            type="button"
            className="btn btn-secondary"
            title="Import a .mockforge.json bundle exported from any MockForge workspace"
            disabled={importMutation.isPending}
            onClick={() => fileInputRef.current?.click()}
          >
            {importMutation.isPending ? 'Importing...' : 'Import .mockforge.json'}
          </button>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => setShowForm((prev) => !prev)}
          >
            {showForm ? 'Cancel' : '+ New Project'}
          </button>
        </div>
      </div>

      {showForm && (
        <form className="panel form-panel" onSubmit={handleSubmit}>
          <h3>Create Project</h3>
          {formError && <div className="alert alert-error">{formError}</div>}
          <div className="form-grid">
            <label className="field">
              <span>Project Name</span>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. E-Commerce API"
                required
              />
            </label>
            <label className="field">
              <span>Base Path (prefix only, e.g. /api/v1)</span>
              <input
                type="text"
                value={basePath}
                onChange={(e) => setBasePath(e.target.value)}
                placeholder="/api"
              />
            </label>
            <label className="field">
              <span>Storage Mode</span>
              <select
                value={storageMode}
                onChange={(e) => setStorageMode(e.target.value as StorageMode)}
              >
                <option value="PERSISTENT">PERSISTENT (SQLite)</option>
                <option value="EPHEMERAL">EPHEMERAL (In-Memory)</option>
                <option value="HYBRID">HYBRID</option>
              </select>
            </label>
            <label className="field field-full">
              <span>Description</span>
              <input
                type="text"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Optional summary of this mock API"
              />
            </label>
          </div>
          <div className="form-actions">
            <button
              type="submit"
              className="btn btn-primary"
              disabled={createMutation.isPending}
            >
              {createMutation.isPending ? 'Creating...' : 'Create Project'}
            </button>
          </div>
        </form>
      )}

      {isLoading && <div className="panel">Loading projects...</div>}
      {error && (
        <div className="alert alert-error">
          Failed to load projects: {extractErrorMessage(error)}
        </div>
      )}

      {!isLoading && projects.length === 0 ? (
        <div className="panel empty-state">
          <img src="/logo.png" alt="MockForge" className="empty-logo" />
          <h3>No projects yet</h3>
          <p className="muted">Create a project to define resources, relationships, and mock data.</p>
        </div>
      ) : (
        <div className="projects-grid">
          {projects.map((project) => {
            const fullBaseUrl = `${RUNTIME_ORIGIN}${project.basePath}`;
            return (
              <div key={project.id} className="panel project-card">
                <div className="panel-header">
                  <Link to={`/projects/${project.id}`} className="project-title" style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                    <img src="/icon.png" alt="" className="card-icon" />
                    <span>{project.name}</span>
                  </Link>
                  <span className={`status-badge status-${project.status.toLowerCase()}`}>
                    {project.status}
                  </span>
                </div>

                {project.description && <p className="muted">{project.description}</p>}

                <div className="meta-row">
                  <code>{project.basePath}</code>
                  <CopyButton value={fullBaseUrl} label="Copy URL" />
                  <span className="meta-chip">{project.storageMode}</span>
                  <span className="meta-chip">v{project.configVersion}</span>
                </div>

                <div className="panel-header">
                  <Link to={`/projects/${project.id}`} className="btn btn-secondary btn-sm">
                    Open Workspace
                  </Link>
                  {project.status === 'RUNNING' && (
                    <button
                      type="button"
                      className="btn btn-warning btn-sm"
                      disabled={stopMutation.isPending}
                      onClick={() => stopMutation.mutate(project.id)}
                    >
                      ⏹ Stop
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    disabled={deleteMutation.isPending}
                    onClick={() => deleteMutation.mutate(project.id)}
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
  );
}
