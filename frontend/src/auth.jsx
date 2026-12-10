import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { api, getToken, setToken } from './api.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setTokenState] = useState(getToken());

  const authenticate = useCallback(async (path, email, password) => {
    const res = await api(path, { method: 'POST', body: { email, password } });
    setToken(res.token);
    setTokenState(res.token);
  }, []);

  const login = useCallback((email, password) => authenticate('/api/auth/login', email, password), [authenticate]);
  const register = useCallback((email, password) => authenticate('/api/auth/register', email, password), [authenticate]);

  const logout = useCallback(() => {
    setToken(null);
    setTokenState(null);
  }, []);

  const value = useMemo(
    () => ({ isAuth: !!token, login, register, logout }),
    [token, login, register, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
