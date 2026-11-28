import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, projectsApi, resourcesApi } from '@/api/client';
import { DataManager } from '@/components/DataManager';
import { RelationshipsManager } from '@/components/RelationshipsManager';
import { ResourceSchemaBuilder } from '@/components/ResourceSchemaBuilder';
import { useWorkspaceStore } from '@/store/useWorkspaceStore';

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

  const { data: project, isLoading: projectLoading } = useQuery({
    queryKey: ['project', projectId],
    queryFn: () => projectsApi.get(projectId),
    enabled: Boolean(projectId),
  });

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

  const handleFeedback = (type: 'success' | 'error', text: string) => {
    showToast({ type, text });
  };

  if (projectLoading) {
    return <div className="page-container"><div className="card">Loading project...</div></div>;
  }

  if (!project) {
    return (
      <div className="page-container">
        <div className="card">
          <h3>Project not found</h3>
          <Link to="/" className="btn btn-secondary btn-sm">Back to Projects</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="page-container">
      <div className="workspace-header card">
        <div>
          <Link to="/" className="muted back-link">← All Projects</Link>
          <div className="workspace-title-row">
            <h2>{project.name}</h2>
            <span className={`badge badge-${project.status.toLowerCase()}`}>
              {project.status}
            </span>
          </div>
          <div className="project-meta">
            <code>{project.basePath}</code>
            <span className="meta-pill">{project.storageMode}</span>
            <span className="meta-pill">v{project.configVersion}</span>
          </div>
        </div>
        <button
          type="button"
          className="btn btn-primary"
          disabled={publishMutation.isPending}
          onClick={() => publishMutation.mutate()}
        >
          {publishMutation.isPending ? 'Publishing...' : 'Publish Snapshot'}
        </button>
      </div>

      {toast && (
        <div className={`alert alert-${toast.type}`}>
          <span>{toast.text}</span>
          <button type="button" className="alert-close" onClick={clearToast}>×</button>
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
