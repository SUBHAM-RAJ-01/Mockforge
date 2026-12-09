import { useState } from 'react';
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { BrowserRouter, Link, Route, Routes, useLocation } from 'react-router-dom';
import { monitoringApi } from '@/api/client';
import { RUNTIME_ORIGIN } from '@/api/runtime';
import { GuidedTour } from '@/components/GuidedTour';
import { KnowMorePage } from '@/pages/KnowMorePage';
import { ProjectsPage } from '@/pages/ProjectsPage';
import { ProjectWorkspacePage } from '@/pages/ProjectWorkspacePage';
import { ServerPage } from '@/pages/ServerPage';
import './App.css';

const TOUR_STORAGE_KEY = 'mockend.tour.dismissed';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

export function AppRoutes() {
  const location = useLocation();
  const isServer = location.pathname === '/server';
  const isKnowMore = location.pathname === '/know-more';
  const isHome = location.pathname === '/';

  const [tourOpen, setTourOpen] = useState<boolean>(() => {
    try {
      return window.localStorage.getItem(TOUR_STORAGE_KEY) !== '1';
    } catch {
      return false;
    }
  });

  const { data: health } = useQuery({
    queryKey: ['footer-health'],
    queryFn: monitoringApi.getHealth,
    refetchInterval: 15000,
    retry: false,
  });

  const closeTour = () => {
    setTourOpen(false);
    try {
      window.localStorage.setItem(TOUR_STORAGE_KEY, '1');
    } catch {
      // ignore storage errors in restricted environments
    }
  };

  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand-link">
          <img src="/icon.png" alt="MockEnd" className="brand-mark" />
          <span className="brand-name">MockEnd</span>
          <span className="brand-tag">workbench</span>
        </Link>
        <nav className="topbar-nav">
          <Link to="/" className={isHome ? 'nav-active' : ''}>Projects</Link>
          <Link to="/server" className={isServer ? 'nav-active' : ''}>Server</Link>
          <Link to="/know-more" className={isKnowMore ? 'nav-active' : ''}>Know More</Link>
        </nav>
      </header>

      <main className="app-main">
        <Routes>
          <Route path="/" element={<ProjectsPage />} />
          <Route path="/projects/:projectId" element={<ProjectWorkspacePage />} />
          <Route path="/server" element={<ServerPage />} />
          <Route path="/know-more" element={<KnowMorePage />} />
        </Routes>
      </main>

      <footer className="app-footer">
        <div className="footer-brand">
          <img src="/icon.png" alt="MockEnd" className="footer-logo" />
          <span className="brand-name" style={{ fontSize: '0.95rem' }}>MockEnd</span>
          <span className="muted">v1.0.0</span>
        </div>

        <div className="footer-links">
          <Link to="/server" className="footer-status" title="View live server metrics">
            <span className={`status-dot ${health?.status === 'UP' ? 'dot-up' : 'dot-down'}`} />
            <span>Runtime: {RUNTIME_ORIGIN}</span>
          </Link>
          <Link to="/">Projects</Link>
          <Link to="/server">Monitor</Link>
          <Link to="/know-more">Know More</Link>
          <a href={`${RUNTIME_ORIGIN}/_mockend/health`} target="_blank" rel="noopener noreferrer">
            Health JSON
          </a>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setTourOpen(true)}>
            Take a Tour
          </button>
        </div>
      </footer>

      <GuidedTour open={tourOpen} onClose={closeTour} />
    </div>
  );
}

function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <AppRoutes />
      </BrowserRouter>
    </QueryClientProvider>
  );
}

export default App;
