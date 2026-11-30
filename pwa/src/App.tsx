import { Route, Routes } from 'react-router-dom';
import OfflineBanner from './components/OfflineBanner';
import SplashScreen from './screens/SplashScreen';
import SignIn from './screens/SignIn';
import DashboardStub from './screens/DashboardStub';
import { AuthProvider } from './auth/AuthProvider';
import RequireAuth from './auth/RequireAuth';

export function App(): JSX.Element {
  return (
    <AuthProvider>
      <OfflineBanner />
      <Routes>
        <Route path="/" element={<SplashScreen />} />
        <Route path="/signin" element={<SignIn />} />
        <Route
          path="/dashboard"
          element={
            <RequireAuth>
              <DashboardStub />
            </RequireAuth>
          }
        />
        <Route path="*" element={<SplashScreen />} />
      </Routes>
    </AuthProvider>
  );
}

export default App;
