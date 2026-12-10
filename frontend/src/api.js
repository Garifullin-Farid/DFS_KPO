const TOKEN_KEY = 'dfs_token';

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

function authHeaders() {
  const token = getToken();
  return token ? { Authorization: 'Bearer ' + token } : {};
}

async function send(path, options) {
  try {
    return await fetch(path, options);
  } catch {
    throw new Error('Не удалось связаться с сервером');
  }
}

async function readResponse(res) {
  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    const err = new Error((data && data.message) || 'Ошибка запроса (' + res.status + ')');
    err.status = res.status;
    throw err;
  }
  return data;
}

export async function api(path, { method = 'GET', body } = {}) {
  const headers = authHeaders();
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await send(path, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  return readResponse(res);
}

export async function upload(path, file) {
  const form = new FormData();
  form.append('file', file);
  const res = await send(path, { method: 'POST', headers: authHeaders(), body: form });
  return readResponse(res);
}

export async function download(path, filename) {
  const res = await send(path, { headers: authHeaders() });
  if (!res.ok) {
    await readResponse(res);
  }
  const url = URL.createObjectURL(await res.blob());
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}
