export function matchesDateRange(isoDateStr, startDate, endDate) {
  if (!isoDateStr) return true;
  const datePart = String(isoDateStr).slice(0, 10);
  if (startDate && datePart < startDate) return false;
  if (endDate && datePart > endDate) return false;
  return true;
}

export function matchesSearch(record, query, fields) {
  if (!query || !query.trim()) return true;
  const q = query.trim().toLowerCase();
  return fields.some((f) => String(record?.[f] || '').toLowerCase().includes(q));
}

export function extractItems(apiResponse) {
  const payload = apiResponse?.data;
  if (Array.isArray(payload)) return payload;
  if (Array.isArray(payload?.items)) return payload.items;
  return [];
}
