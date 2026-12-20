/**
 * Production settings. The API is served by the same site under /api (a reverse proxy forwards it to Spring Boot),
 * which the HttpOnly SameSite=Strict auth cookie requires.
 */
export const environment = {
  production: true,
  apiUrl: '/api/v1'
};
