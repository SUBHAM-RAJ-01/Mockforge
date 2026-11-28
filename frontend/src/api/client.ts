import axios from 'axios';
import type {
  CreateCustomEndpointRequest,
  CreateProjectRequest,
  CreateRelationshipRequest,
  CreateResourceRequest,
  CreateScenarioRequest,
  CreateSimulationRuleRequest,
  CustomEndpoint,
  MockRecord,
  PaginatedRecords,
  Project,
  RecordQueryParams,
  Relationship,
  RequestLog,
  Resource,
  Scenario,
  SimulationRule,
  UpdateCustomEndpointRequest,
  UpdateProjectRequest,
  UpdateResourceRequest,
} from '@/types/api';

export const apiClient = axios.create({
  baseURL: '/_mockforge/v1',
  headers: {
    'Content-Type': 'application/json',
  },
});

export function extractErrorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as
      | { error?: string; message?: string; details?: string[] }
      | undefined;
    if (data?.details && data.details.length > 0) {
      return `${data.error ?? 'Error'}: ${data.details.join('; ')}`;
    }
    if (data?.error) {
      return data.error;
    }
    if (data?.message) {
      return data.message;
    }
    return err.message;
  }
  if (err instanceof Error) {
    return err.message;
  }
  return 'An unexpected error occurred';
}

export const projectsApi = {
  list: async (): Promise<Project[]> => {
    const { data } = await apiClient.get<Project[]>('/projects');
    return data;
  },
  get: async (id: string): Promise<Project> => {
    const { data } = await apiClient.get<Project>(`/projects/${id}`);
    return data;
  },
  create: async (payload: CreateProjectRequest): Promise<Project> => {
    const { data } = await apiClient.post<Project>('/projects', payload);
    return data;
  },
  update: async (id: string, payload: UpdateProjectRequest): Promise<Project> => {
    const { data } = await apiClient.put<Project>(`/projects/${id}`, payload);
    return data;
  },
  delete: async (id: string): Promise<void> => {
    await apiClient.delete(`/projects/${id}`);
  },
  publish: async (id: string): Promise<{ message: string; projectId: string }> => {
    const { data } = await apiClient.post<{ message: string; projectId: string }>(
      `/projects/${id}/publish`,
    );
    return data;
  },
  stop: async (id: string): Promise<{ message: string; projectId: string }> => {
    const { data } = await apiClient.post<{ message: string; projectId: string }>(
      `/projects/${id}/stop`,
    );
    return data;
  },
  exportBundle: async (id: string): Promise<Record<string, unknown>> => {
    const { data } = await apiClient.get<Record<string, unknown>>(`/projects/${id}/export`);
    return data;
  },
  importBundle: async (bundle: Record<string, unknown>): Promise<Project> => {
    const { data } = await apiClient.post<Project>('/projects/import', bundle);
    return data;
  },
  exportOpenApi: async (id: string): Promise<Record<string, unknown>> => {
    const { data } = await apiClient.get<Record<string, unknown>>(`/projects/${id}/openapi.json`);
    return data;
  },
};

export interface MonitorStats {
  heapUsedBytes: number;
  heapMaxBytes: number;
  heapUsedMb: number;
  heapMaxMb: number;
  heapPercent: number;
  uptimeMs: number;
  totalProjects: number;
  runningProjects: number;
  totalResources: number;
  totalRecords: number;
  activeSnapshots: number;
  javaVersion: string;
  availableProcessors: number;
}

export const monitoringApi = {
  getStats: async (): Promise<MonitorStats> => {
    const { data } = await apiClient.get<MonitorStats>('/monitor/stats');
    return data;
  },
  getHealth: async (): Promise<{ status: string; timestamp: string }> => {
    const { data } = await axios.get<{ status: string; timestamp: string }>(
      '/_mockforge/health',
    );
    return data;
  },
};

export const customEndpointsApi = {
  listByProject: async (projectId: string): Promise<CustomEndpoint[]> => {
    const { data } = await apiClient.get<CustomEndpoint[]>(`/projects/${projectId}/endpoints`);
    return data;
  },
  create: async (
    projectId: string,
    payload: CreateCustomEndpointRequest,
  ): Promise<CustomEndpoint> => {
    const { data } = await apiClient.post<CustomEndpoint>(
      `/projects/${projectId}/endpoints`,
      payload,
    );
    return data;
  },
  update: async (
    endpointId: string,
    payload: UpdateCustomEndpointRequest,
  ): Promise<CustomEndpoint> => {
    const { data } = await apiClient.put<CustomEndpoint>(`/endpoints/${endpointId}`, payload);
    return data;
  },
  delete: async (endpointId: string): Promise<void> => {
    await apiClient.delete(`/endpoints/${endpointId}`);
  },
};

export const scenariosApi = {
  listByProject: async (projectId: string): Promise<Scenario[]> => {
    const { data } = await apiClient.get<Scenario[]>(`/projects/${projectId}/scenarios`);
    return data;
  },
  create: async (projectId: string, payload: CreateScenarioRequest): Promise<Scenario> => {
    const { data } = await apiClient.post<Scenario>(`/projects/${projectId}/scenarios`, payload);
    return data;
  },
  activate: async (scenarioId: string): Promise<Scenario> => {
    const { data } = await apiClient.post<Scenario>(`/scenarios/${scenarioId}/activate`);
    return data;
  },
  delete: async (scenarioId: string): Promise<void> => {
    await apiClient.delete(`/scenarios/${scenarioId}`);
  },
  addRule: async (
    scenarioId: string,
    payload: CreateSimulationRuleRequest,
  ): Promise<SimulationRule> => {
    const { data } = await apiClient.post<SimulationRule>(`/scenarios/${scenarioId}/rules`, payload);
    return data;
  },
  toggleRule: async (ruleId: string): Promise<SimulationRule> => {
    const { data } = await apiClient.patch<SimulationRule>(`/simulation-rules/${ruleId}/toggle`);
    return data;
  },
  deleteRule: async (ruleId: string): Promise<void> => {
    await apiClient.delete(`/simulation-rules/${ruleId}`);
  },
};

export const inspectorApi = {
  listLogs: async (
    projectId: string,
    params: { limit?: number; method?: string; search?: string } = {},
  ): Promise<RequestLog[]> => {
    const sp = new URLSearchParams();
    if (params.limit) sp.set('limit', String(params.limit));
    if (params.method) sp.set('method', params.method);
    if (params.search) sp.set('search', params.search);
    const q = sp.toString();
    const { data } = await apiClient.get<RequestLog[]>(
      `/projects/${projectId}/logs${q ? `?${q}` : ''}`,
    );
    return data;
  },
  clearLogs: async (projectId: string): Promise<void> => {
    await apiClient.delete(`/projects/${projectId}/logs`);
  },
};

export const resourcesApi = {
  listByProject: async (projectId: string): Promise<Resource[]> => {
    const { data } = await apiClient.get<Resource[]>(`/projects/${projectId}/resources`);
    return data;
  },
  create: async (projectId: string, payload: CreateResourceRequest): Promise<Resource> => {
    const { data } = await apiClient.post<Resource>(`/projects/${projectId}/resources`, payload);
    return data;
  },
  update: async (resourceId: string, payload: UpdateResourceRequest): Promise<Resource> => {
    const { data } = await apiClient.put<Resource>(`/resources/${resourceId}`, payload);
    return data;
  },
  delete: async (resourceId: string): Promise<void> => {
    await apiClient.delete(`/resources/${resourceId}`);
  },
};

export const relationshipsApi = {
  listByProject: async (projectId: string): Promise<Relationship[]> => {
    const { data } = await apiClient.get<Relationship[]>(`/projects/${projectId}/relationships`);
    return data;
  },
  create: async (
    projectId: string,
    payload: CreateRelationshipRequest,
  ): Promise<Relationship> => {
    const { data } = await apiClient.post<Relationship>(
      `/projects/${projectId}/relationships`,
      payload,
    );
    return data;
  },
  delete: async (relationshipId: string): Promise<void> => {
    await apiClient.delete(`/relationships/${relationshipId}`);
  },
};

export const recordsApi = {
  list: async (
    resourceId: string,
    params: RecordQueryParams = {},
  ): Promise<PaginatedRecords> => {
    const searchParams = new URLSearchParams();
    if (params.page) searchParams.set('page', String(params.page));
    if (params.limit) searchParams.set('limit', String(params.limit));
    if (params.sortBy) searchParams.set('sortBy', params.sortBy);
    if (params.order) searchParams.set('order', params.order);
    if (params.filter) {
      params.filter.forEach((f) => searchParams.append('filter', f));
    }
    const query = searchParams.toString();
    const { data } = await apiClient.get<PaginatedRecords>(
      `/resources/${resourceId}/records${query ? `?${query}` : ''}`,
    );
    return data;
  },
  create: async (
    resourceId: string,
    payload: Record<string, unknown>,
  ): Promise<MockRecord> => {
    const { data } = await apiClient.post<MockRecord>(`/resources/${resourceId}/records`, payload);
    return data;
  },
  update: async (
    resourceId: string,
    recordId: string,
    payload: Record<string, unknown>,
  ): Promise<MockRecord> => {
    const { data } = await apiClient.put<MockRecord>(
      `/resources/${resourceId}/records/${recordId}`,
      payload,
    );
    return data;
  },
  delete: async (resourceId: string, recordId: string): Promise<void> => {
    await apiClient.delete(`/resources/${resourceId}/records/${recordId}`);
  },
  generate: async (
    resourceId: string,
    count: number,
    seed?: number,
  ): Promise<{ created: number; records: MockRecord[] }> => {
    const { data } = await apiClient.post<{ created: number; records: MockRecord[] }>(
      `/resources/${resourceId}/records/generate`,
      { count, seed },
    );
    return data;
  },
  bulkImport: async (
    resourceId: string,
    rows: Record<string, unknown>[],
  ): Promise<{ created: number; records: MockRecord[] }> => {
    const { data } = await apiClient.post<{ created: number; records: MockRecord[] }>(
      `/resources/${resourceId}/records/bulk`,
      rows,
    );
    return data;
  },
  clearAll: async (resourceId: string): Promise<{ deleted: number }> => {
    const { data } = await apiClient.delete<{ deleted: number }>(
      `/resources/${resourceId}/records`,
    );
    return data;
  },
};
