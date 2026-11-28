import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Link, Route, Routes, useLocation } from 'react-router-dom';
import { ProjectsPage } from '@/pages/ProjectsPage';
import { ProjectWorkspacePage } from '@/pages/ProjectWorkspacePage';
import { ServerPage } from '@/pages/ServerPage';
import './App.css';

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
  const isHome = location.pathname === '/';

  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand-link">
          <img src="/icon.png" alt="MockForge" className="brand-mark" />
          <span className="brand-name">MockForge</span>
          <span className="brand-tag">workbench</span>
        </Link>
        <nav className="topbar-nav">
          <Link to="/" className={isHome ? 'nav-active' : ''}>Projects</Link>
          <Link to="/server" className={isServer ? 'nav-active' : ''}>Server</Link>
        </nav>
      </header>

      <main className="app-main">
        <Routes>
          <Route path="/" element={<ProjectsPage />} />
          <Route path="/projects/:projectId" element={<ProjectWorkspacePage />} />
          <Route path="/server" element={<ServerPage />} />
        </Routes>
      </main>

      <footer className="app-footer">
        <div className="footer-brand">
          <img src="/logo.png" alt="MockForge" className="footer-logo" />
          <span>v0.1.0-SNAPSHOT</span>
        </div>
        <span>Runtime target: http://localhost:8080</span>
      </footer>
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
