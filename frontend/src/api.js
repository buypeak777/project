export async function api(path, body) {
  const response = await fetch('/api' + path, {
    credentials: 'same-origin',
    cache: 'no-store',
    ...(body === undefined ? {} : {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    }),
  });
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const error = new Error(data?.message || (response.status === 503 ? '服务暂时不可用，请稍后重试。' : '请求失败，请稍后重试。'));
    error.status = response.status;
    throw error;
  }
  return data;
}

export const statusLabels = {
  PENDING: '待开通',
  ACTIVE: '有效',
  EXPIRED: '已到期',
  REVOKED: '已停用',
};

export function formatExpiry(value) {
  if (value === null || value === undefined || value === '') return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).format(date);
}
