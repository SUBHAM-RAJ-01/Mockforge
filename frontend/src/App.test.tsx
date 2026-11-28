import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { projectsApi, relationshipsApi, resourcesApi } from '@/api/client';
import { RelationshipsManager } from '@/components/RelationshipsManager';
import { ResourceSchemaBuilder } from '@/components/ResourceSchemaBuilder';
import { ProjectsPage } from '@/pages/ProjectsPage';
import type { Project, Resource } from '@/types/api';

vi.mock('@/api/client', async () => {
  const actual = await vi.importActual<typeof import('@/api/client')>('@/api/client');
  return {
    ...actual,
    projectsApi: {
      list: vi.fn(),
      get: vi.fn(),
      create: vi.fn(),
      update: vi.fn(),
      delete: vi.fn(),
      publish: vi.fn(),
    },
    resourcesApi: {
      listByProject: vi.fn(),
      create: vi.fn(),
      update: vi.fn(),
      delete: vi.fn(),
    },
    relationshipsApi: {
      listByProject: vi.fn(),
      create: vi.fn(),
      delete: vi.fn(),
    },
  };
});

function renderWithProviders(ui: React.ReactElement) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('MockForge Dashboard UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders projects list and creates a new project', async () => {
    const sampleProject: Project = {
      id: 'proj_1',
      name: 'Demo API',
      slug: 'demo-api',
      basePath: '/api',
      storageMode: 'PERSISTENT',
      status: 'STOPPED',
      configVersion: 1,
      createdAt: '2026-11-28T00:00:00',
      updatedAt: '2026-11-28T00:00:00',
    };

    vi.mocked(projectsApi.list).mockResolvedValue([sampleProject]);
    vi.mocked(projectsApi.create).mockResolvedValue({
      ...sampleProject,
      id: 'proj_2',
      name: 'Orders API',
      slug: 'orders-api',
    });

    renderWithProviders(<ProjectsPage />);

    expect(await screen.findByText('Demo API')).toBeInTheDocument();

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: '+ New Project' }));
    await user.type(screen.getByPlaceholderText('e.g. E-Commerce API'), 'Orders API');
    await user.click(screen.getByRole('button', { name: 'Create Project' }));

    await waitFor(() => {
      expect(projectsApi.create).toHaveBeenCalledWith(
        expect.objectContaining({
          name: 'Orders API',
          basePath: '/api',
          storageMode: 'PERSISTENT',
        }),
      );
    });
  });

  it('creates a resource schema with fields', async () => {
    vi.mocked(resourcesApi.create).mockResolvedValue({
      id: 'res_1',
      projectId: 'proj_1',
      name: 'Users',
      slug: 'users',
      schemaVersion: 1,
      timestamps: true,
      fields: [],
      createdAt: '2026-11-28T00:00:00',
      updatedAt: '2026-11-28T00:00:00',
    });

    const onFeedback = vi.fn();
    renderWithProviders(
      <ResourceSchemaBuilder
        projectId="proj_1"
        basePath="/api"
        resources={[]}
        onFeedback={onFeedback}
      />,
    );

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: '+ Add Resource' }));
    await user.type(screen.getByPlaceholderText('e.g. Users'), 'Users');
    await user.type(screen.getByPlaceholderText('Field name'), 'email');
    await user.click(screen.getByRole('button', { name: 'Create Resource' }));

    await waitFor(() => {
      expect(resourcesApi.create).toHaveBeenCalledWith(
        'proj_1',
        expect.objectContaining({ name: 'Users' }),
      );
    });
  });

  it('defines a relationship between two resources', async () => {
    const resources: Resource[] = [
      {
        id: 'res_users',
        projectId: 'proj_1',
        name: 'Users',
        slug: 'users',
        schemaVersion: 1,
        timestamps: true,
        fields: [],
        createdAt: '',
        updatedAt: '',
      },
      {
        id: 'res_orders',
        projectId: 'proj_1',
        name: 'Orders',
        slug: 'orders',
        schemaVersion: 1,
        timestamps: true,
        fields: [],
        createdAt: '',
        updatedAt: '',
      },
    ];

    vi.mocked(relationshipsApi.listByProject).mockResolvedValue([]);
    vi.mocked(relationshipsApi.create).mockResolvedValue({
      id: 'rel_1',
      sourceResourceId: 'res_users',
      targetResourceId: 'res_orders',
      relationType: 'ONE_TO_MANY',
      sourceField: 'id',
      targetField: 'userId',
      createdAt: '',
    });

    const onFeedback = vi.fn();
    renderWithProviders(
      <RelationshipsManager
        projectId="proj_1"
        basePath="/api"
        resources={resources}
        onFeedback={onFeedback}
      />,
    );

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: 'Add Relationship' }));

    await waitFor(() => {
      expect(relationshipsApi.create).toHaveBeenCalledWith(
        'proj_1',
        expect.objectContaining({
          sourceResourceId: 'res_users',
          targetResourceId: 'res_orders',
          relationType: 'ONE_TO_MANY',
        }),
      );
    });
  });
});
