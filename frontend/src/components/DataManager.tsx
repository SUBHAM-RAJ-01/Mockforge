import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { extractErrorMessage, recordsApi } from '@/api/client';
import { CopyButton } from '@/components/CopyButton';
import type { MockRecord, Resource } from '@/types/api';

interface DataManagerProps {
  resources: Resource[];
  selectedResourceId: string | null;
  onSelectResource: (id: string) => void;
  onFeedback: (type: 'success' | 'error', text: string) => void;
}

export function DataManager({
  resources,
  selectedResourceId,
  onSelectResource,
  onFeedback,
}: DataManagerProps) {
  const queryClient = useQueryClient();
  const activeResource =
    resources.find((r) => r.id === selectedResourceId) ?? resources[0] ?? null;

  const [page, setPage] = useState(1);
  const [filterInput, setFilterInput] = useState('');
  const [appliedFilter, setAppliedFilter] = useState('');
  const [sortBy, setSortBy] = useState('');
  const [order, setOrder] = useState<'asc' | 'desc'>('asc');

  const [editorMode, setEditorMode] = useState<'form' | 'json'>('form');
  const [editingRecord, setEditingRecord] = useState<MockRecord | null>(null);
  const [showEditor, setShowEditor] = useState(false);
  const [formValues, setFormValues] = useState<Record<string, string>>({});
  const [jsonText, setJsonText] = useState('{}');
  const [showImport, setShowImport] = useState(false);
  const [importJson, setImportJson] = useState('[]');

  useEffect(() => {
    setPage(1);
    setShowEditor(false);
  }, [activeResource?.id]);

  const { data: recordsPage, isLoading } = useQuery({
    queryKey: ['records', activeResource?.id, page, appliedFilter, sortBy, order],
    enabled: Boolean(activeResource?.id),
    queryFn: () =>
      recordsApi.list(activeResource!.id, {
        page,
        limit: 10,
        filter: appliedFilter ? [appliedFilter] : undefined,
        sortBy: sortBy || undefined,
        order: sortBy ? order : undefined,
      }),
  });

  const openCreateEditor = () => {
    if (!activeResource) return;
    const initial: Record<string, string> = {};
    activeResource.fields.forEach((f) => {
      initial[f.name] = f.defaultValue ?? '';
    });
    setEditingRecord(null);
    setFormValues(initial);
    setJsonText(JSON.stringify(initial, null, 2));
    setShowEditor(true);
  };

  const openEditEditor = (record: MockRecord) => {
    if (!activeResource) return;
    const initial: Record<string, string> = {};
    activeResource.fields.forEach((f) => {
      const val = record[f.name];
      initial[f.name] =
        val === undefined || val === null
          ? ''
          : typeof val === 'object'
            ? JSON.stringify(val)
            : String(val);
    });
    setEditingRecord(record);
    setFormValues(initial);
    const { id: _id, createdAt: _c, updatedAt: _u, ...editable } = record;
    setJsonText(JSON.stringify(editable, null, 2));
    setShowEditor(true);
  };

  const buildPayloadFromForm = (): Record<string, unknown> => {
    if (!activeResource) return {};
    const payload: Record<string, unknown> = {};
    for (const field of activeResource.fields) {
      const raw = formValues[field.name] ?? '';
      if (raw === '') continue;
      if (field.type === 'BOOLEAN') {
        payload[field.name] = raw.toLowerCase() === 'true';
      } else if (field.type === 'INTEGER') {
        const parsed = Number.parseInt(raw, 10);
        payload[field.name] = Number.isNaN(parsed) ? raw : parsed;
      } else if (field.type === 'NUMBER') {
        const parsed = Number.parseFloat(raw);
        payload[field.name] = Number.isNaN(parsed) ? raw : parsed;
      } else if (field.type === 'JSON' || field.type === 'ARRAY') {
        try {
          payload[field.name] = JSON.parse(raw);
        } catch {
          payload[field.name] = raw;
        }
      } else {
        payload[field.name] = raw;
      }
    }
    return payload;
  };

  const saveMutation = useMutation({
    mutationFn: async () => {
      if (!activeResource) throw new Error('No resource selected');
      const payload =
        editorMode === 'json'
          ? (JSON.parse(jsonText) as Record<string, unknown>)
          : buildPayloadFromForm();

      if (editingRecord) {
        return recordsApi.update(activeResource.id, editingRecord.id, payload);
      }
      return recordsApi.create(activeResource.id, payload);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['records', activeResource?.id] });
      onFeedback('success', editingRecord ? 'Record updated' : 'Record created');
      setShowEditor(false);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (recordId: string) => recordsApi.delete(activeResource!.id, recordId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['records', activeResource?.id] });
      onFeedback('success', 'Record deleted');
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const importMutation = useMutation({
    mutationFn: async () => {
      if (!activeResource) return;
      const items = JSON.parse(importJson) as Record<string, unknown>[];
      if (!Array.isArray(items)) {
        throw new Error('JSON import must be an array of objects');
      }
      return recordsApi.bulkImport(activeResource.id, items);
    },
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['records', activeResource?.id] });
      setShowImport(false);
      onFeedback('success', `Imported ${res?.created ?? 0} record(s)`);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const generateMutation = useMutation({
    mutationFn: (count: number) => recordsApi.generate(activeResource!.id, count),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['records', activeResource?.id] });
      onFeedback('success', `Generated ${res.created} mock record(s)`);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const clearAllMutation = useMutation({
    mutationFn: () => recordsApi.clearAll(activeResource!.id),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['records', activeResource?.id] });
      onFeedback('success', `Cleared ${res.deleted} record(s)`);
    },
    onError: (err) => onFeedback('error', extractErrorMessage(err)),
  });

  const handleExport = () => {
    const data = recordsPage?.data ?? [];
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${activeResource?.slug ?? 'records'}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleExportCsv = () => {
    const data = recordsPage?.data ?? [];
    if (data.length === 0 || !activeResource) return;
    const cols = ['id', ...activeResource.fields.map((f) => f.name)];
    const escape = (v: unknown) => {
      const s = v === null || v === undefined ? '' : typeof v === 'object' ? JSON.stringify(v) : String(v);
      return `"${s.replace(/"/g, '""')}"`;
    };
    const csv = [cols.join(','), ...data.map((row) => cols.map((c) => escape(row[c])).join(','))].join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${activeResource.slug}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  if (resources.length === 0 || !activeResource) {
    return (
      <div className="panel empty-state">
        <p className="muted">Create a resource in the Resources tab first to manage records.</p>
      </div>
    );
  }

  return (
    <div className="section-stack">
      <div className="section-toolbar">
        <div className="inline-actions">
          <label className="inline-label">
            <span>Resource</span>
            <select
              value={activeResource.id}
              onChange={(e) => onSelectResource(e.target.value)}
            >
              {resources.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name} ({r.slug})
                </option>
              ))}
            </select>
          </label>
        </div>
        <div className="inline-actions" style={{ flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={generateMutation.isPending}
            onClick={() => generateMutation.mutate(10)}
          >
            {generateMutation.isPending ? 'Generating...' : '✦ Generate 10'}
          </button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleExport}>
            Export JSON
          </button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleExportCsv}>
            Export CSV
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setShowImport((prev) => !prev)}
          >
            Import JSON
          </button>
          <button
            type="button"
            className="btn btn-danger btn-sm"
            disabled={clearAllMutation.isPending}
            onClick={() => clearAllMutation.mutate()}
          >
            Clear All
          </button>
          <button type="button" className="btn btn-primary btn-sm" onClick={openCreateEditor}>
            + Add Record
          </button>
        </div>
      </div>

      {showImport && (
        <div className="panel form-panel">
          <h4>Import JSON Array</h4>
          <textarea
            className="json-editor"
            rows={6}
            value={importJson}
            onChange={(e) => setImportJson(e.target.value)}
          />
          <div className="form-actions">
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={importMutation.isPending}
              onClick={() => importMutation.mutate()}
            >
              {importMutation.isPending ? 'Importing...' : 'Run Import'}
            </button>
          </div>
        </div>
      )}

      {showEditor && (
        <div className="panel form-panel">
          <div className="panel-header">
            <h4>{editingRecord ? `Edit ${editingRecord.id}` : `New ${activeResource.name}`}</h4>
            <div className="inline-actions">
              <button
                type="button"
                className={`btn btn-sm ${editorMode === 'form' ? 'btn-primary' : 'btn-secondary'}`}
                onClick={() => setEditorMode('form')}
              >
                Form
              </button>
              <button
                type="button"
                className={`btn btn-sm ${editorMode === 'json' ? 'btn-primary' : 'btn-secondary'}`}
                onClick={() => setEditorMode('json')}
              >
                JSON
              </button>
            </div>
          </div>

          {editorMode === 'form' ? (
            <div className="form-grid">
              {activeResource.fields.map((field) => (
                <label key={field.id} className="field">
                  <span>
                    {field.name} <small className="muted">({field.type})</small>
                    {field.required ? ' *' : ''}
                  </span>
                  <input
                    type="text"
                    value={formValues[field.name] ?? ''}
                    onChange={(e) =>
                      setFormValues((prev) => ({ ...prev, [field.name]: e.target.value }))
                    }
                    placeholder={field.defaultValue ?? `Enter ${field.name}`}
                  />
                </label>
              ))}
            </div>
          ) : (
            <textarea
              className="json-editor"
              rows={8}
              value={jsonText}
              onChange={(e) => setJsonText(e.target.value)}
            />
          )}

          <div className="form-actions">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setShowEditor(false)}
            >
              Cancel
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={saveMutation.isPending}
              onClick={() => saveMutation.mutate()}
            >
              {saveMutation.isPending ? 'Saving...' : 'Save Record'}
            </button>
          </div>
        </div>
      )}

      <div className="panel filter-bar">
        <input
          type="text"
          placeholder="Filter (e.g. age:gte:18)"
          value={filterInput}
          onChange={(e) => setFilterInput(e.target.value)}
        />
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={() => {
            setPage(1);
            setAppliedFilter(filterInput.trim());
          }}
        >
          Apply Filter
        </button>
        {appliedFilter && (
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setFilterInput('');
              setAppliedFilter('');
              setPage(1);
            }}
          >
            Clear
          </button>
        )}
        <select value={sortBy} onChange={(e) => setSortBy(e.target.value)}>
          <option value="">Sort by...</option>
          {activeResource.fields.map((f) => (
            <option key={f.id} value={f.name}>
              {f.name}
            </option>
          ))}
        </select>
        <select value={order} onChange={(e) => setOrder(e.target.value as 'asc' | 'desc')}>
          <option value="asc">ASC</option>
          <option value="desc">DESC</option>
        </select>
      </div>

      <div className="panel">
        {isLoading ? (
          <p>Loading records...</p>
        ) : !recordsPage || recordsPage.data.length === 0 ? (
          <p className="muted">No records found.</p>
        ) : (
          <>
            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    {activeResource.fields.map((f) => (
                      <th key={f.id}>{f.name}</th>
                    ))}
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {recordsPage.data.map((rec) => (
                    <tr key={rec.id}>
                      <td>
                        <div className="inline-actions">
                          <code>{rec.id}</code>
                          <CopyButton value={rec.id} label="Copy" />
                        </div>
                      </td>
                      {activeResource.fields.map((f) => {
                        const val = rec[f.name];
                        const display =
                          val === undefined || val === null
                            ? '—'
                            : typeof val === 'object'
                              ? JSON.stringify(val)
                              : String(val);
                        return <td key={f.id}>{display}</td>;
                      })}
                      <td className="inline-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEditEditor(rec)}
                        >
                          Edit
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          onClick={() => deleteMutation.mutate(rec.id)}
                        >
                          Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="pagination-bar">
              <span className="muted">
                Page {recordsPage.page} of {Math.max(1, recordsPage.totalPages)} ({recordsPage.total} total)
              </span>
              <div className="inline-actions">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={page <= 1}
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={page >= recordsPage.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
