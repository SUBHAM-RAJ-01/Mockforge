import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, relationshipsApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import { RELATION_TYPES, type RelationType, type Resource } from '@/types/api';

const RUNTIME_ORIGIN = 'http://localhost:8080';

interface RelationshipsManagerProps {
  projectId: string;
  basePath: string;
  resources: Resource[];
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

export function RelationshipsManager({
  projectId,
  basePath,
  resources,
  onFeedback,
}: RelationshipsManagerProps) {
  const queryClient = useQueryClient();
  const [sourceResourceId, setSourceResourceId] = useState('');
  const [targetResourceId, setTargetResourceId] = useState('');
  const [relationType, setRelationType] = useState<RelationType>('ONE_TO_MANY');
  const [sourceField, setSourceField] = useState('');
  const [targetField, setTargetField] = useState('');

  const { data: relationships = [], isLoading } = useQuery({
    queryKey: ['relationships', projectId],
    queryFn: () => relationshipsApi.listByProject(projectId),
  });

  const createMutation = useMutation({
    mutationFn: () =>
      relationshipsApi.create(projectId, {
        sourceResourceId: sourceResourceId || resources[0]?.id || '',
        targetResourceId: targetResourceId || resources[1]?.id || resources[0]?.id || '',
        relationType,
        sourceField: sourceField.trim() || undefined,
        targetField: targetField.trim() || undefined,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['relationships', projectId] });
      setSourceField('');
      setTargetField('');
      onFeedback('success', 'Relationship added. Publish Snapshot to activate nested routes.');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => relationshipsApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['relationships', projectId] });
      onFeedback('success', 'Relationship deleted');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const resourceById = new Map(resources.map((r) => [r.id, r]));

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (resources.length < 2) {
      onFeedback('error', 'Define at least two resources before creating relationships.');
      return;
    }
    createMutation.mutate();
  };

  return (
    <div className="section-stack">
      <div className="section-toolbar">
        <div>
          <h3>Relationships</h3>
          <p className="muted">
            Link resources for nested routes (<code>{basePath}/users/:id/orders</code>) and{' '}
            <code>?expand=...</code> responses.
          </p>
        </div>
      </div>

      <form className="panel form-panel" onSubmit={handleCreate}>
        <h4>Define Relationship</h4>
        <div className="form-grid">
          <label className="field">
            <span>Source Resource</span>
            <select
              value={sourceResourceId || resources[0]?.id || ''}
              onChange={(e) => setSourceResourceId(e.target.value)}
            >
              {resources.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name} ({r.slug})
                </option>
              ))}
            </select>
          </label>

          <label className="field">
            <span>Relation Type</span>
            <select
              value={relationType}
              onChange={(e) => setRelationType(e.target.value as RelationType)}
            >
              {RELATION_TYPES.map((t) => (
                <option key={t} value={t}>
                  {t}
                </option>
              ))}
            </select>
          </label>

          <label className="field">
            <span>Target Resource</span>
            <select
              value={targetResourceId || resources[1]?.id || resources[0]?.id || ''}
              onChange={(e) => setTargetResourceId(e.target.value)}
            >
              {resources.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name} ({r.slug})
                </option>
              ))}
            </select>
          </label>

          <label className="field">
            <span>Source Field (optional)</span>
            <input
              type="text"
              value={sourceField}
              onChange={(e) => setSourceField(e.target.value)}
              placeholder="Defaults to id"
            />
          </label>

          <label className="field">
            <span>Target Field (optional)</span>
            <input
              type="text"
              value={targetField}
              onChange={(e) => setTargetField(e.target.value)}
              placeholder="e.g. userId"
            />
          </label>
        </div>
        <div className="form-actions">
          <button
            type="submit"
            className="btn btn-primary"
            disabled={createMutation.isPending || resources.length < 2}
          >
            {createMutation.isPending ? 'Creating...' : 'Add Relationship'}
          </button>
        </div>
      </form>

      {isLoading ? (
        <div className="panel">Loading relationships...</div>
      ) : relationships.length === 0 ? (
        <div className="panel empty-state">
          <p className="muted">No relationships defined for this project.</p>
        </div>
      ) : (
        <div className="panel table-scroll">
          <table className="data-table">
            <thead>
              <tr>
                <th>Source</th>
                <th>Type</th>
                <th>Target</th>
                <th>Join Mapping</th>
                <th>Nested &amp; Expand Routes</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {relationships.map((rel) => {
                const src = resourceById.get(rel.sourceResourceId);
                const tgt = resourceById.get(rel.targetResourceId);
                const nestedUrl = `${RUNTIME_ORIGIN}${basePath}/${src?.slug ?? 'source'}/{id}/${tgt?.slug ?? 'target'}`;
                const expandUrl = `${RUNTIME_ORIGIN}${basePath}/${src?.slug ?? 'source'}?expand=${tgt?.slug ?? 'target'}`;

                return (
                  <tr key={rel.id}>
                    <td>{src?.name ?? rel.sourceResourceId}</td>
                    <td>
                      <span className="meta-chip">{rel.relationType}</span>
                    </td>
                    <td>{tgt?.name ?? rel.targetResourceId}</td>
                    <td>
                      <code>{rel.sourceField}</code> → <code>{rel.targetField}</code>
                    </td>
                    <td>
                      <div className="inline-actions">
                        <CopyButton value={nestedUrl} label="Copy Nested URL" />
                        <CopyButton value={expandUrl} label="Copy ?expand" />
                      </div>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => deleteMutation.mutate(rel.id)}
                      >
                        Delete
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
