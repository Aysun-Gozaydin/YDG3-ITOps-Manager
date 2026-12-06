// Uygulamanın yönlendirme (route) tablosu ve erişim koruması (Guard).
// Sayfalar "lazy" yüklenir: bir sayfanın kodu ancak o sayfa açılınca indirilir.
import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext.jsx';
import { isAdmin, isStaff } from './lib/roles.js';
import AppShell from './components/layout/AppShell.jsx';
import LoginPage from './pages/LoginPage.jsx';
import ChangePasswordPage from './pages/ChangePasswordPage.jsx';

// Sayfalar ayrı parçalar halinde yüklenir (Recharts yalnızca grafik sayfaları açılınca indirilir).
const DashboardPage = lazy(() => import('./pages/DashboardPage.jsx'));
const DepartmentsPage = lazy(() => import('./pages/DepartmentsPage.jsx'));
const EmployeesPage = lazy(() => import('./pages/EmployeesPage.jsx'));
const UsersPage = lazy(() => import('./pages/UsersPage.jsx'));
const ProfilePage = lazy(() => import('./pages/ProfilePage.jsx'));
const AssetsPage = lazy(() => import('./pages/AssetsPage.jsx'));
const AssetDetailPage = lazy(() => import('./pages/AssetDetailPage.jsx'));
const RiskPage = lazy(() => import('./pages/RiskPage.jsx'));
const AssignmentFormPage = lazy(() => import('./pages/AssignmentFormPage.jsx'));
const CategoriesPage = lazy(() => import('./pages/CategoriesPage.jsx'));
const ProcurementPage = lazy(() => import('./pages/ProcurementPage.jsx'));
const AssignmentsPage = lazy(() => import('./pages/AssignmentsPage.jsx'));
const TicketsPage = lazy(() => import('./pages/TicketsPage.jsx'));
const ReportsPage = lazy(() => import('./pages/ReportsPage.jsx'));
const MaintenancePage = lazy(() => import('./pages/MaintenancePage.jsx'));
const NotificationsPage = lazy(() => import('./pages/NotificationsPage.jsx'));
const AuditLogsPage = lazy(() => import('./pages/AuditLogsPage.jsx'));
const FaultsPage = lazy(() => import('./pages/FaultsPage.jsx'));
const WarrantyPage = lazy(() => import('./pages/WarrantyPage.jsx'));
const MyAssignmentsPage = lazy(() => import('./pages/MyAssignmentsPage.jsx'));
const MyAssetsPage = lazy(() => import('./pages/MyAssetsPage.jsx'));

function FullPageLoader() {
  return (
    <div className="grid min-h-full place-items-center" role="status">
      <span className="h-8 w-8 animate-spin rounded-full border-2 border-brand-200 border-t-brand-600" />
      <span className="sr-only">Yükleniyor</span>
    </div>
  );
}

// Yönlendirme kuralları:
// - oturum yok         -> /login
// - mustChangePassword -> yalnızca /change-password
// - staffOnly / adminOnly sayfa -> yetkisiz rol ana sayfaya döner (asıl yetki backend'de)
function Guard({ children, page, staffOnly = false, adminOnly = false }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) return <FullPageLoader />;
  if (page === 'login') {
    if (!user) return children;
    return <Navigate to={user.mustChangePassword ? '/change-password' : '/'} replace />;
  }
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (user.mustChangePassword && page !== 'change-password') return <Navigate to="/change-password" replace />;
  if (staffOnly && !isStaff(user)) return <Navigate to="/" replace />;
  if (adminOnly && !isAdmin(user)) return <Navigate to="/" replace />;
  return children;
}

const staff = (el) => <Guard page="app" staffOnly>{el}</Guard>;

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Guard page="login"><LoginPage /></Guard>} />
      <Route path="/change-password" element={<Guard page="change-password"><ChangePasswordPage /></Guard>} />
      {/* Yazdırılabilir tutanak: menüsüz tam sayfa (tüm roller; çalışan yalnızca kendi zimmeti, backend 403) */}
      <Route path="/assignments/:assignmentId/form" element={<Guard page="app"><Suspense fallback={<FullPageLoader />}><AssignmentFormPage /></Suspense></Guard>} />
      <Route element={<Guard page="app"><AppShell /></Guard>}>
        <Route index element={<DashboardPage />} />
        <Route path="profile" element={<ProfilePage />} />
        <Route path="assets" element={staff(<AssetsPage />)} />
        <Route path="assets/:assetId" element={staff(<AssetDetailPage />)} />
        <Route path="categories" element={staff(<CategoriesPage />)} />
        <Route path="procurement" element={staff(<ProcurementPage />)} />
        <Route path="assignments" element={staff(<AssignmentsPage />)} />
        <Route path="my/assignments" element={<MyAssignmentsPage />} />
        <Route path="my/assets" element={<MyAssetsPage />} />
        <Route path="tickets" element={<TicketsPage />} />
        <Route path="reports" element={staff(<ReportsPage />)} />
        <Route path="risk" element={staff(<RiskPage />)} />
        <Route path="maintenance" element={staff(<MaintenancePage />)} />
        <Route path="faults" element={staff(<FaultsPage />)} />
        <Route path="warranty" element={staff(<WarrantyPage />)} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="audit-logs" element={<Guard page="app" adminOnly><AuditLogsPage /></Guard>} />
        <Route path="departments" element={staff(<DepartmentsPage />)} />
        <Route path="employees" element={staff(<EmployeesPage />)} />
        <Route path="users" element={staff(<UsersPage />)} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
