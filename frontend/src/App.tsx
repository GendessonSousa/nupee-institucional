import { useState } from 'react';
import { createBrowserRouter, Navigate, RouterProvider, type RouteObject } from 'react-router-dom';
import { AdminLayout } from './components/admin/AdminLayout';
import { ProtectedRoute } from './components/auth/ProtectedRoute';
import { AuthProvider } from './contexts/AuthContext';
import { AdminInstitutionalPage } from './pages/AdminInstitutionalPage';
import { AdminTeamPage } from './pages/AdminTeamPage';
import { LandingPage } from './pages/LandingPage';
import { LoginPage } from './pages/LoginPage';
import './App.css';

export const appRoutes: RouteObject[] = [
  { path: '/', element: <LandingPage /> },
  { path: '/login', element: <LoginPage /> },
  {
    path: '/admin',
    element: <ProtectedRoute />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <Navigate to="/admin/institucional" replace /> },
          { path: 'institucional', element: <AdminInstitutionalPage /> },
          { path: 'equipe', element: <AdminTeamPage /> },
          { path: '*', element: <Navigate to="/admin/institucional" replace /> },
        ],
      },
    ],
  },
  { path: '*', element: <Navigate to="/" replace /> },
];

export function App() {
  const [router] = useState(() => createBrowserRouter(appRoutes));

  return (
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>
  );
}

export default App;
