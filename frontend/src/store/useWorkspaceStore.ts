import { create } from 'zustand';

export type WorkspaceTab = 'resources' | 'endpoints' | 'scenarios' | 'inspector' | 'relationships' | 'data';

export interface ToastMessage {
  type: 'success' | 'error';
  text: string;
}

interface WorkspaceState {
  activeTab: WorkspaceTab;
  selectedResourceId: string | null;
  toast: ToastMessage | null;
  setActiveTab: (tab: WorkspaceTab) => void;
  setSelectedResourceId: (id: string | null) => void;
  showToast: (toast: ToastMessage) => void;
  clearToast: () => void;
}

export const useWorkspaceStore = create<WorkspaceState>((set) => ({
  activeTab: 'resources',
  selectedResourceId: null,
  toast: null,
  setActiveTab: (activeTab) => set({ activeTab }),
  setSelectedResourceId: (selectedResourceId) => set({ selectedResourceId }),
  showToast: (toast) => set({ toast }),
  clearToast: () => set({ toast: null }),
}));
