// Axios istemcisi: tüm istekler /api/v1 altına gider (Vite proxy backend'e iletir).
// Her isteğe JWT eklenir (Authorization: Bearer). errorMessage() backend hatasını okunur metne çevirir.
import axios from 'axios';

// Token yalnızca sessionStorage'da tutulur (sekme kapanınca silinir). Parola hiçbir yerde saklanmaz.
const TOKEN_KEY = 'itops.token';

export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (token) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
};

const api = axios.create({ baseURL: '/api/v1' });

api.interceptors.request.use((config) => {
  const token = tokenStore.get();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Backend ErrorResponse { status, message, fieldErrors } biçimini kullanıcıya okunur mesaja çevirir.
export function errorMessage(error, fallback = 'Beklenmeyen bir hata oluştu.') {
  if (!error?.response) return 'Sunucuya ulaşılamadı. Lütfen biraz sonra yeniden deneyin.';
  const data = error.response.data;
  if (data?.fieldErrors) return Object.values(data.fieldErrors).join(' ');
  if (data?.message) return data.message;
  return fallback;
}

export default api;
