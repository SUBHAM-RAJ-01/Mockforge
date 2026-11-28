import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, resourcesApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import {
  FIELD_TYPES,
  type FieldDefinition,
  type FieldType,
  type Resource,
} from '@/types/api';

const RUNTIME_ORIGIN = 'http://localhost:8080';

interface EditableField {
  name: string;
  type: FieldType;
  required: boolean;
  unique: boolean;
  defaultValue: string;
}

interface ResourceSchemaBuilderProps {
  projectId: string;
  basePath: string;
  resources: Resource[];
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

const emptyField = (): EditableField => ({
  name: '',
  type: 'STRING',
  required: false,
  unique: false,
  defaultValue: '',
});

function parseDefaultValue(raw: string, type: FieldType): unknown {
  const trimmed = raw.trim();
  if (!trimmed) return undefined;
  if (type === 'BOOLEAN') return trimmed.toLowerCase() === 'true';
  if (type === 'INTEGER') {
    const parsed = parseInt(trimmed, 10);
    return Number.isNaN(parsed) ? trimmed : parsed;
  }
  if (type === 'NUMBER') {
    const parsed = parseFloat(trimmed);
    return Number.isNaN(parsed) ? trimmed : parsed;
  }
  if (type === 'JSON' || type === 'ARRAY') {
    try {
      return JSON.parse(trimmed);
    } catch {
      return trimmed;
    }
  }
  return trimmed;
}

function buildSamplePayload(resource: Resource): string {
  const sample: Record<string, unknown> = {};
  for (const field of resource.fields) {
    if (field.type === 'INTEGER') sample[field.name] = 1;
    else if (field.type === 'NUMBER') sample[field.name] = 9.99;
    else if (field.type === 'BOOLEAN') sample[field.name] = true;
    else if (field.type === 'EMAIL') sample[field.name] = 'user@example.com';
    else if (field.type === 'URL') sample[field.name] = 'https://example.com';
    else if (field.type === 'DATE') sample[field.name] = '2026-11-28';
    else if (field.type === 'ARRAY') sample[field.name] = ['item'];
    else sample[field.name] = `sample_${field.name}`;
  }
  return JSON.stringify(sample);
}

export function ResourceSchemaBuilder({
  projectId,
  basePath,
  resources,
  onFeedback,
}: ResourceSchemaBuilderProps) {
  const queryClient = useQueryClient();
  const [editingId, setEditingId] = useState<string | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [name, setName] = useState('');
  const [timestamps, setTimestamps] = useState(true);
  const [fields, setFields] = useState<EditableField[]>([
    { name: 'name', type: 'STRING', required: true, unique: false, defaultValue: '' },
  ]);

  const resetForm = () => {
    setEditingId(null);
    setName('');
    setTimestamps(true);
    setFields([emptyField()]);
    setShowForm(false);
  };

  const startEdit = (resource: Resource) => {
    setEditingId(resource.id);
    setName(resource.name);
    setTimestamps(resource.timestamps);
    setFields(
      resource.fields.map((f) => ({
        name: f.name,
        type: f.type,
        required: f.required,
        unique: f.unique,
        defaultValue: f.defaultValue ?? '',
      })),
    );
    setShowForm(true);
  };

  const saveMutation = useMutation({
    mutationFn: async () => {
      const payloadFields: FieldDefinition[] = fields
        .filter((f) => f.name.trim().length > 0)
        .map((f) => ({
          name: f.name.trim(),
          type: f.type,
          required: f.required,
          unique: f.unique,
          defaultValue: parseDefaultValue(f.defaultValue, f.type),
        }));

      if (editingId) {
        return resourcesApi.update(editingId, {
          name: name.trim(),
          timestamps,
          fields: payloadFields,
        });
      }
      return resourcesApi.create(projectId, {
        name: name.trim(),
        timestamps,
        fields: payloadFields,
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['resources', projectId] });
      onFeedback('success', editingId ? 'Resource updated' : 'Resource created');
      resetForm();
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => resourcesApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['resources', projectId] });
      onFeedback('success', 'Resource deleted');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const updateField = (index: number, patch: Partial<EditableField>) => {
    setFields((prev) => prev.map((f, i) => (i === index ? { ...f, ...patch } : f)));
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) {
      onFeedback('error', 'Resource name is required');
      return;
    }
    if (fields.every((f) => !f.name.trim())) {
      onFeedback('error', 'Add at least one field');
      return;
    }
    saveMutation.mutate();
  };

  return (
    <div className="section-stack">
      <div className="section-toolbar">
        <div>
          <h3>Resources &amp; Schemas</h3>
          <p className="muted">Define resource models, field constraints, and copy generated endpoints.</p>
        </div>
        <button
          type="button"
          className="btn btn-primary"
          onClick={() => {
            if (showForm) {
              resetForm();
            } else {
              setEditingId(null);
              setName('');
              setFields([emptyField()]);
              setShowForm(true);
            }
          }}
        >
          {showForm ? 'Cancel' : '+ Add Resource'}
        </button>
      </div>

      {showForm && (
        <form className="panel form-panel" onSubmit={handleSubmit}>
          <h4>{editingId ? 'Edit Resource' : 'New Resource'}</h4>
          <div className="form-grid">
            <label className="field">
              <span>Resource Name</span>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Users"
                required
              />
            </label>
            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={timestamps}
                onChange={(e) => setTimestamps(e.target.checked)}
              />
              <span>Auto-generate createdAt / updatedAt</span>
            </label>
          </div>

          <div className="fields-editor">
            <div className="fields-editor-header">
              <span>
                Fields{' '}
                <small className="muted">
                  (start with a letter, alphanumeric/underscore only; <code>id</code>,{' '}
                  <code>createdAt</code>, <code>updatedAt</code> are auto-generated)
                </small>
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setFields((prev) => [...prev, emptyField()])}
              >
                + Add Field
              </button>
            </div>
            {fields.map((field, idx) => (
              <div key={idx} className="field-row">
                <input
                  type="text"
                  placeholder="Field name"
                  value={field.name}
                  onChange={(e) => updateField(idx, { name: e.target.value })}
                />
                <select
                  value={field.type}
                  onChange={(e) => updateField(idx, { type: e.target.value as FieldType })}
                >
                  {FIELD_TYPES.map((t) => (
                    <option key={t} value={t}>
                      {t}
                    </option>
                  ))}
                </select>
                <input
                  type="text"
                  placeholder="Default value"
                  value={field.defaultValue}
                  onChange={(e) => updateField(idx, { defaultValue: e.target.value })}
                />
                <label className="checkbox-inline">
                  <input
                    type="checkbox"
                    checked={field.required}
                    onChange={(e) => updateField(idx, { required: e.target.checked })}
                  />
                  Req
                </label>
                <label className="checkbox-inline">
                  <input
                    type="checkbox"
                    checked={field.unique}
                    onChange={(e) => updateField(idx, { unique: e.target.checked })}
                  />
                  Uniq
                </label>
                <button
                  type="button"
                  className="btn btn-danger btn-sm"
                  disabled={fields.length === 1}
                  onClick={() => setFields((prev) => prev.filter((_, i) => i !== idx))}
                >
                  ×
                </button>
              </div>
            ))}
          </div>

          <div className="form-actions">
            <button type="submit" className="btn btn-primary" disabled={saveMutation.isPending}>
              {saveMutation.isPending ? 'Saving...' : editingId ? 'Update Resource' : 'Create Resource'}
            </button>
          </div>
        </form>
      )}

      {resources.length === 0 ? (
        <div className="panel empty-state">
          <p className="muted">No resources defined yet. Add a resource to generate CRUD endpoints.</p>
        </div>
      ) : (
        <div className="section-stack">
          {resources.map((res) => {
            const collectionUrl = `${RUNTIME_ORIGIN}${basePath}/${res.slug}`;
            const itemUrl = `${collectionUrl}/{id}`;
            const postCurl = `curl -X POST "${collectionUrl}" -H "Content-Type: application/json" -d '${buildSamplePayload(res)}'`;
            const routes = [
              { method: 'GET', url: collectionUrl, curl: `curl "${collectionUrl}"` },
              { method: 'POST', url: collectionUrl, curl: postCurl },
              { method: 'GET', url: itemUrl, curl: null },
              { method: 'PATCH', url: itemUrl, curl: null },
              { method: 'DELETE', url: itemUrl, curl: null },
            ];

            return (
              <div key={res.id} className="panel section-stack">
                <div className="panel-header">
                  <div className="meta-row">
                    <h4>{res.name}</h4>
                    <code>
                      {basePath}/{res.slug}
                    </code>
                    <CopyButton value={collectionUrl} label="Copy Endpoint" />
                    <span className="meta-chip">v{res.schemaVersion}</span>
                  </div>
                  <div className="inline-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => startEdit(res)}
                    >
                      Edit Schema
                    </button>
                    <button
                      type="button"
                      className="btn btn-danger btn-sm"
                      disabled={deleteMutation.isPending}
                      onClick={() => deleteMutation.mutate(res.id)}
                    >
                      Delete
                    </button>
                  </div>
                </div>

                <div className="table-scroll">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Field</th>
                        <th>Type</th>
                        <th>Required</th>
                        <th>Unique</th>
                        <th>Default</th>
                      </tr>
                    </thead>
                    <tbody>
                      {res.fields.map((f) => (
                        <tr key={f.id}>
                          <td>
                            <code>{f.name}</code>
                          </td>
                          <td>{f.type}</td>
                          <td>{f.required ? 'Yes' : 'No'}</td>
                          <td>{f.unique ? 'Yes' : 'No'}</td>
                          <td>{f.defaultValue ?? '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="endpoints-drawer">
                  <span className="muted">Generated Endpoints</span>
                  {routes.map((route, idx) => (
                    <div key={`${route.method}-${idx}`} className="endpoint-row">
                      <div className="endpoint-left">
                        <span className={`method-pill method-${route.method.toLowerCase()}`}>
                          {route.method}
                        </span>
                        <span className="endpoint-url">{route.url}</span>
                      </div>
                      <div className="inline-actions">
                        <CopyButton value={route.url} label="Copy URL" />
                        {route.curl && <CopyButton value={route.curl} label="Copy cURL" />}
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
