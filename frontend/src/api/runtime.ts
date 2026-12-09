/**
 * Runtime origin for generated mock APIs and management endpoints.
 * In Vite dev mode (:3000 / :5173), points to the local Spring Boot server (:8080).
 * In production (served from Spring Boot static/), uses the current origin automatically.
 */
const isViteDev =
  typeof window !== 'undefined' &&
  (window.location.port === '3000' || window.location.port === '5173');

export const RUNTIME_ORIGIN = isViteDev
  ? 'http://localhost:8080'
  : typeof window !== 'undefined'
    ? window.location.origin
    : 'http://localhost:8080';
