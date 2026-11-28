import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, projectsApi, resourcesApi } from '@/api/client';

import { CopyButton } from '@/components/CopyButton';
import { CustomEndpointsManager } from '@/components/CustomEndpointsManager';
import { DataManager } from '@/components/DataManager';
import { RelationshipsManager } from '@/components/RelationshipsManager';
import { RequestInspector } from '@/components/RequestInspector';
import { ResourceSchemaBuilder } from '@/components/ResourceSchemaBuilder';
import { ScenariosManager } from '@/components/ScenariosManager';
import { useWorkspaceStore } from '@/store/useWorkspaceStore';
import type { StorageMode } from '@/types/api';

const RUNTIME_ORIGIN = 'http://localhost:8080';

export function ProjectWorkspacePage() {
  const { projectId = '' } = useParams();
  const queryClient = useQueryClient();
  const {
    activeTab,
    setActiveTab,
    selectedResourceId,
    setSelectedResourceId,
    toast,
    showToast,
    clearToast,
  } = useWorkspaceStore();

  const [editingSettings, setEditingSettings] = useState(false);
  const [editName, setEditName] = useState('');
  const [editBasePath, setEditBasePath] = useState('');
  const [editStorageMode, setEditStorageMode] = useState<StorageMode>('PERSISTENT');
  const [editAuthEnabled, setEditAuthEnabled] = useState(false);
  const [editAuthToken, setEditAuthToken] = useState('');

  const { data: project, isLoading: projectLoading } = useQuery({
    queryKey: ['project', projectId],
    queryFn: () => projectsApi.get(projectId),
    enabled: Boolean(projectId),
  });

  useEffect(() => {
    if (project) {
      setEditName(project.name);
      setEditBasePath(project.basePath);
      setEditStorageMode(project.storageMode);
      setEditAuthEnabled(Boolean(project.authEnabled));
      setEditAuthToken(project.authToken ?? '');
    }
  }, [project]);

  const { data: resources = [] } = useQuery({
    queryKey: ['resources', projectId],
    queryFn: () => resourcesApi.listByProject(projectId),
    enabled: Boolean(projectId),
  });

  const publishMutation = useMutation({
    mutationFn: () => projectsApi.publish(projectId),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['project', projectId] });
      showToast({ type: 'success', text: res.message });
    },
    onError: (err) => showToast({ type: 'error', text: extractErrorMessage(err) }),
  });

  const stopMutation = useMutation({
    mutationFn: () => projectsApi.stop(projectId),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['project', projectId] });
      showToast({ type: 'success', text: res.message });
    },
    onError: (err) => showToast({ type: 'error', text: extractErrorMessage(err) }),
  });

  const updateSettingsMutation = useMutation({
    mutationFn: () =>
      projectsApi.update(projectId, {
        name: editName.trim(),
        basePath: editBasePath.trim() || '/api',
        storageMode: editStorageMode,
        authEnabled: editAuthEnabled,
        authToken: editAuthToken.trim(),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['project', projectId] });
      setEditingSettings(false);
      showToast({
        type: 'success',
        text: 'Project settings updated. Click Publish Snapshot to apply to live routes.',
      });
    },
    onError: (err) => showToast({ type: 'error', text: extractErrorMessage(err) }),
  });

  const handleFeedback = (type: 'success' | 'error', text: string) => {
    showToast({ type, text });
  };

  const downloadJson = (data: Record<string, unknown>, filename: string) => {
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleExportBundle = async () => {
    try {
      const bundle = await projectsApi.exportBundle(projectId);
      downloadJson(bundle, `${project?.slug ?? 'project'}.mockforge.json`);
      showToast({ type: 'success', text: 'Exported .mockforge.json bundle.' });
    } catch (err) {
      showToast({ type: 'error', text: extractErrorMessage(err) });
    }
  };

  const handleExportOpenApi = async () => {
    try {
      const spec = await projectsApi.exportOpenApi(projectId);
      downloadJson(spec, `${project?.slug ?? 'project'}.openapi.json`);
      showToast({ type: 'success', text: 'Exported OpenAPI 3.0.3 spec.' });
    } catch (err) {
      showToast({ type: 'error', text: extractErrorMessage(err) });
    }
  };

  if (projectLoading) {
    return (
      <div className="page-stack">
        <div className="panel">Loading project...</div>
      </div>
    );
  }

  if (!project) {
    return (
      <div className="page-stack">
        <div className="panel">
          <h3>Project not found</h3>
          <Link to="/" className="btn btn-secondary btn-sm">
            Back to Projects
          </Link>
        </div>
      </div>
    );
  }

  const baseUrl = `${RUNTIME_ORIGIN}${project.basePath}`;

  return (
    <div className="page-stack">
      <div className="panel workspace-banner">
        <div>
          <Link to="/" className="back-link">
            ← All Projects
          </Link>
          <div className="workspace-title-row">
            <img src="/icon.png" alt="" className="page-icon" />
            <h2>{project.name}</h2>
            <span className={`status-badge status-${project.status.toLowerCase()}`}>
              {project.status}
            </span>
          </div>
          <div className="meta-row">
            <code>{baseUrl}</code>
            <CopyButton value={baseUrl} label="Copy Base URL" />
            <span className="meta-chip">{project.storageMode}</span>
            <span className="meta-chip">v{project.configVersion}</span>
            {project.authEnabled && <span className="meta-chip">🔒 Bearer Auth</span>}
          </div>
        </div>
        <div className="inline-actions" style={{ flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={handleExportBundle}
          >
            Export JSON
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={handleExportOpenApi}
          >
            OpenAPI 3.0
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setEditingSettings((prev) => !prev)}
          >
            {editingSettings ? 'Close Settings' : 'Edit Settings'}
          </button>
          {project.status === 'RUNNING' && (
            <button
              type="button"
              className="btn btn-danger btn-sm"
              disabled={stopMutation.isPending}
              onClick={() => stopMutation.mutate()}
            >
              {stopMutation.isPending ? 'Stopping...' : '⏹ Stop Project'}
            </button>
          )}
          <button
            type="button"
            className="btn btn-primary"
            disabled={publishMutation.isPending}
            onClick={() => publishMutation.mutate()}
          >
            {publishMutation.isPending ? 'Publishing...' : '▶ Publish Snapshot'}
          </button>
        </div>
      </div>

      {editingSettings && (
        <form
          className="panel form-panel"
          onSubmit={(e) => {
            e.preventDefault();
            updateSettingsMutation.mutate();
          }}
        >
          <h4>Project Settings</h4>
          <div className="form-grid">
            <label className="field">
              <span>Name</span>
              <input
                type="text"
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                required
              />
            </label>
            <label className="field">
              <span>Base Path (e.g. /api/v1)</span>
              <input
                type="text"
                value={editBasePath}
                onChange={(e) => setEditBasePath(e.target.value)}
                required
              />
            </label>
            <label className="field">
              <span>Storage Mode</span>
              <select
                value={editStorageMode}
                onChange={(e) => setEditStorageMode(e.target.value as StorageMode)}
              >
                <option value="PERSISTENT">PERSISTENT</option>
                <option value="EPHEMERAL">EPHEMERAL</option>
                <option value="HYBRID">HYBRID</option>
              </select>
            </label>
            <label className="field">
              <span style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <input
                  type="checkbox"
                  checked={editAuthEnabled}
                  onChange={(e) => setEditAuthEnabled(e.target.checked)}
                  style={{ width: 'auto' }}
                />
                Require Bearer Token (401 Guard)
              </span>
              <input
                type="text"
                value={editAuthToken}
                onChange={(e) => setEditAuthToken(e.target.value)}
                placeholder="Optional exact token (leave blank for any Bearer token)"
                disabled={!editAuthEnabled}
              />
            </label>
          </div>
          <div className="form-actions">
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={updateSettingsMutation.isPending}
            >
              {updateSettingsMutation.isPending ? 'Saving...' : 'Save Settings'}
            </button>
          </div>
        </form>
      )}

      {project.status !== 'RUNNING' && (
        <div className="panel-subtle">
          <span className="muted">
            Draft mode: click <strong>Publish Snapshot</strong> to activate live routes at{' '}
            <code>{baseUrl}/&lt;resource&gt;</code>.
          </span>
        </div>
      )}

      {toast && (
        <div className={`alert alert-${toast.type}`}>
          <span>{toast.text}</span>
          <button type="button" className="alert-close" onClick={clearToast}>
            ×
          </button>
        </div>
      )}

      <div className="tabs-bar">
        <button
          type="button"
          className={`tab-btn ${activeTab === 'resources' ? 'active' : ''}`}
          onClick={() => setActiveTab('resources')}
        >
          Resources &amp; Schema ({resources.length})
        </button>
        <button
          type="button"
          className={`tab-btn ${activeTab === 'endpoints' ? 'active' : ''}`}
          onClick={() => setActiveTab('endpoints')}
        >
          Custom Endpoints
        </button>
        <button
          type="button"
          className={`tab-btn ${activeTab === 'scenarios' ? 'active' : ''}`}
          onClick={() => setActiveTab('scenarios')}
        >
          Scenarios
        </button>
        <button
          type="button"
          className={`tab-btn ${activeTab === 'inspector' ? 'active' : ''}`}
          onClick={() => setActiveTab('inspector')}
        >
          Inspector
        </button>
        <button
          type="button"
          className={`tab-btn ${activeTab === 'relationships' ? 'active' : ''}`}
          onClick={() => setActiveTab('relationships')}
        >
          Relationships
        </button>
        <button
          type="button"
          className={`tab-btn ${activeTab === 'data' ? 'active' : ''}`}
          onClick={() => setActiveTab('data')}
        >
          Data Manager
        </button>
      </div>

      {activeTab === 'resources' && (
        <ResourceSchemaBuilder
          projectId={project.id}
          basePath={project.basePath}
          resources={resources}
          onFeedback={handleFeedback}
        />
      )}

      {activeTab === 'endpoints' && (
        <CustomEndpointsManager
          projectId={project.id}
          basePath={project.basePath}
          projectStatus={project.status}
          onFeedback={handleFeedback}
        />
      )}

      {activeTab === 'scenarios' && (
        <ScenariosManager projectId={project.id} onFeedback={handleFeedback} />
      )}

      {activeTab === 'inspector' && (
        <RequestInspector projectId={project.id} onFeedback={handleFeedback} />
      )}

      {activeTab === 'relationships' && (
        <RelationshipsManager
          projectId={project.id}
          basePath={project.basePath}
          resources={resources}
          onFeedback={handleFeedback}
        />
      )}

      {activeTab === 'data' && (
        <DataManager
          resources={resources}
          selectedResourceId={selectedResourceId}
          onSelectResource={setSelectedResourceId}
          onFeedback={handleFeedback}
        />
      )}
    </div>
  );
}
