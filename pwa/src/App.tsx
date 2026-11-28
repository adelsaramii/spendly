import { Route, Routes } from 'react-router-dom';
import OfflineBanner from './components/OfflineBanner';
import SplashScreen from './screens/SplashScreen';
import SignInStub from './screens/SignInStub';
import DashboardStub from './screens/DashboardStub';

export function App(): JSX.Element {
  return (
    <>
      <OfflineBanner />
      <Routes>
        <Route path="/" element={<SplashScreen />} />
        <Route path="/signin" element={<SignInStub />} />
        <Route path="/dashboard" element={<DashboardStub />} />
        <Route path="*" element={<SplashScreen />} />
      </Routes>
    </>
  );
}

export default App;
