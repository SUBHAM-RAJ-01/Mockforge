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
      <header className="app-header">
        <Link to="/" className="logo-container">
          <img src="/logo.svg" alt="MockForge" className="logo" />
          <h1>MockForge</h1>
        </Link>
        <nav className="header-nav">
          <Link to="/">Projects</Link>
          <a href="/_mockforge/health" target="_blank" rel="noopener noreferrer">
            Health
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
        <p>MockForge v0.1.0-SNAPSHOT | Local-first API Mocking &amp; Simulation</p>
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
