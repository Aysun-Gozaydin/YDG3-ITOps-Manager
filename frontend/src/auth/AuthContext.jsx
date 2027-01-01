// Oturum durumu (giriş yapan kullanıcı) için React Context: login, logout, parola değiştirme.
// Kullanıcı bilgisi her açılışta /auth/me ile backend'den okunur; token yalnızca sessionStorage'dadır.
import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import api, { tokenStore } from '../api/client.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  // Sayfa yenilendiğinde token varsa kullanıcı /auth/me ile yeniden okunur.
  const [loading, setLoading] = useState(Boolean(tokenStore.get()));

  const loadMe = useCallback(async () => {
    const { data } = await api.get('/auth/me');
    setUser(data);
    return data;
  }, []);

  const logout = useCallback(() => {
    // Durumsuz logout: istemci token'i siler. Sunucu çağrısı başarısız olsa da çıkış yapılır.
    // Axios başlığı istek gönderilirken ekler; token o sırada silinmiş olacağı için burada açıkça verilir.
    const token = tokenStore.get();
    if (token) api.post('/auth/logout', null, { headers: { Authorization: `Bearer ${token}` } }).catch(() => {});
    tokenStore.clear();
    setUser(null);
  }, []);

  useEffect(() => {
    if (!tokenStore.get()) return;
    loadMe()
      .catch(() => logout())
      .finally(() => setLoading(false));
  }, [loadMe, logout]);

  // Herhangi bir istekte 401 gelirse (token süresi doldu, hesap pasif vb.) oturum kapatılır.
  useEffect(() => {
    const id = api.interceptors.response.use(
      (r) => r,
      (error) => {
        const isLogin = error.config?.url?.endsWith('/auth/login');
        if (error.response?.status === 401 && !isLogin) {
          tokenStore.clear();
          setUser(null);
        }
        return Promise.reject(error);
      },
    );
    return () => api.interceptors.response.eject(id);
  }, []);

  const login = useCallback(
    async (email, password) => {
      const { data } = await api.post('/auth/login', { email, password });
      tokenStore.set(data.accessToken);
      return loadMe();
    },
    [loadMe],
  );

  const changePassword = useCallback(
    async (currentPassword, newPassword) => {
      await api.post('/auth/change-password', { currentPassword, newPassword });
      return loadMe();
    },
    [loadMe],
  );

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, changePassword }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
