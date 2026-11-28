export type StorageMode = 'EPHEMERAL' | 'PERSISTENT' | 'HYBRID';
export type ProjectStatus = 'STOPPED' | 'RUNNING' | 'ERROR';

export type FieldType =
  | 'STRING'
  | 'NUMBER'
  | 'INTEGER'
  | 'BOOLEAN'
  | 'DATE'
  | 'DATETIME'
  | 'EMAIL'
  | 'URL'
  | 'UUID'
  | 'JSON'
  | 'ARRAY';

export const FIELD_TYPES: FieldType[] = [
  'STRING',
  'NUMBER',
  'INTEGER',
  'BOOLEAN',
  'DATE',
  'DATETIME',
  'EMAIL',
  'URL',
  'UUID',
  'JSON',
  'ARRAY',
];

export type RelationType = 'ONE_TO_ONE' | 'ONE_TO_MANY' | 'MANY_TO_ONE' | 'MANY_TO_MANY';

export const RELATION_TYPES: RelationType[] = [
  'ONE_TO_MANY',
  'MANY_TO_ONE',
  'ONE_TO_ONE',
  'MANY_TO_MANY',
];

export interface Project {
  id: string;
  name: string;
  slug: string;
  basePath: string;
  storageMode: StorageMode;
  status: ProjectStatus;
  description?: string | null;
  authEnabled?: boolean;
  authToken?: string | null;
  configVersion: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProjectRequest {
  name: string;
  basePath?: string;
  storageMode: StorageMode;
  description?: string;
}

export interface UpdateProjectRequest {
  name?: string;
  basePath?: string;
  storageMode?: StorageMode;
  description?: string;
  authEnabled?: boolean;
  authToken?: string;
}

export interface FieldDefinition {
  name: string;
  type: FieldType;
  required?: boolean;
  unique?: boolean;
  defaultValue?: unknown;
}

export interface ResourceField {
  id: string;
  name: string;
  type: FieldType;
  required: boolean;
  unique: boolean;
  defaultValue?: string | null;
  position: number;
}

export interface Resource {
  id: string;
  projectId: string;
  name: string;
  slug: string;
  schemaVersion: number;
  timestamps: boolean;
  fields: ResourceField[];
  createdAt: string;
  updatedAt: string;
}

export interface CreateResourceRequest {
  name: string;
  timestamps?: boolean;
  fields: FieldDefinition[];
}

export interface UpdateResourceRequest {
  name?: string;
  timestamps?: boolean;
  fields?: FieldDefinition[];
}

export interface Relationship {
  id: string;
  sourceResourceId: string;
  targetResourceId: string;
  relationType: RelationType;
  sourceField: string;
  targetField: string;
  createdAt: string;
}

export interface CreateRelationshipRequest {
  sourceResourceId: string;
  targetResourceId: string;
  relationType: RelationType;
  sourceField?: string;
  targetField?: string;
}

export type MockRecord = Record<string, unknown> & {
  id: string;
  createdAt?: string;
  updatedAt?: string;
};

export interface PaginatedRecords {
  data: MockRecord[];
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

export interface RecordQueryParams {
  page?: number;
  limit?: number;
  filter?: string[];
  sortBy?: string;
  order?: 'asc' | 'desc';
}

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface CustomEndpoint {
  id: string;
  projectId: string;
  method: HttpMethod;
  path: string;
  handlerType: string;
  statusCode: number;
  headers: Record<string, string>;
  responseBody: string;
  delayMs: number;
  enabled: boolean;
  description?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCustomEndpointRequest {
  method: HttpMethod;
  path: string;
  statusCode?: number;
  headers?: Record<string, string>;
  responseBody?: string;
  delayMs?: number;
  enabled?: boolean;
  description?: string;
}

export interface UpdateCustomEndpointRequest {
  method?: HttpMethod;
  path?: string;
  statusCode?: number;
  headers?: Record<string, string>;
  responseBody?: string;
  delayMs?: number;
  enabled?: boolean;
  description?: string;
}

export interface SimulationRule {
  id: string;
  scenarioId: string;
  endpointId?: string | null;
  priority: number;
  method: string;
  pathPattern: string;
  delayMs: number;
  jitterMs: number;
  failureRate: number;
  failureStatus: number;
  failureBody: string;
  emptyCollection: boolean;
  rateLimitPerMinute: number;
  seed?: number | null;
  enabled: boolean;
  createdAt: string;
}

export interface Scenario {
  id: string;
  projectId: string;
  name: string;
  isDefault: boolean;
  rules: SimulationRule[];
  createdAt: string;
  updatedAt: string;
}

export interface CreateScenarioRequest {
  name: string;
  isDefault?: boolean;
}

export interface CreateSimulationRuleRequest {
  priority?: number;
  method?: string;
  pathPattern?: string;
  delayMs?: number;
  jitterMs?: number;
  failureRate?: number;
  failureStatus?: number;
  failureBody?: string;
  emptyCollection?: boolean;
  rateLimitPerMinute?: number;
  seed?: number;
  enabled?: boolean;
}

export interface RequestLog {
  id: string;
  projectId: string;
  requestId: string;
  method: HttpMethod;
  path: string;
  status: number;
  durationMs: number;
  query?: string | null;
  headers: Record<string, string>;
  requestBody?: string | null;
  scenario?: string | null;
  responsePreview?: string | null;
  createdAt: string;
}
