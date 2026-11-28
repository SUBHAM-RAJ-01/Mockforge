import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import { ProjectsPage } from '@/pages/ProjectsPage';
import { ProjectWorkspacePage } from '@/pages/ProjectWorkspacePage';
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
  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand-link">
          <img src="/logo.svg" alt="MockForge" className="brand-mark" />
          <span className="brand-name">MockForge</span>
          <span className="brand-tag">workbench</span>
        </Link>
        <nav className="topbar-nav">
          <Link to="/">Projects</Link>
          <a href="http://localhost:8080/_mockforge/health" target="_blank" rel="noopener noreferrer">
            Server Health
          </a>
        </nav>
      </header>

      <main className="app-main">
        <Routes>
          <Route path="/" element={<ProjectsPage />} />
          <Route path="/projects/:projectId" element={<ProjectWorkspacePage />} />
        </Routes>
      </main>

      <footer className="app-footer">
        <span>MockForge v0.1.0-SNAPSHOT</span>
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
