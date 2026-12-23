// A copy of the public lists, used only while the server is asleep.
import events from './events.json';
import venues from './venues.json';
import stats from './stats.json';

const days = Math.max(0, Math.floor((Date.now() - Date.parse('2026-12-23')) / 864e5));
const later = (iso) => { const d = new Date(iso.slice(0, 19) + 'Z'); d.setUTCDate(d.getUTCDate() + days); return d.toISOString().slice(0, 19); };
const list = events.map((e) => ({ ...e, dateTime: later(e.dateTime) }));

export const saved = (endpoint) => {
  const url = new URL(endpoint, 'http://x'), path = url.pathname, q = (k) => (url.searchParams.get(k) || '').toLowerCase();
  if (path === '/events') return list;
  if (path === '/venues') return venues;
  if (path === '/stats') return stats;
  if (path === '/events/vibe') return list.filter((e) => Math.abs(e.energyLevel - Number(q('level'))) <= 2);
  if (path === '/events/category') return q('name') === 'all' ? list : list.filter((e) => (e.category || '').toLowerCase() === q('name'));
  if (path === '/events/search') return list.filter((e) => [e.title, e.description, e.category, e.venue?.name].join(' ').toLowerCase().includes(q('q')));
  let m = path.match(/^\/events\/(\d+)$/); if (m) return list.find((e) => e.id === Number(m[1]));
  m = path.match(/^\/events\/venue\/(\d+)$/); if (m) return list.filter((e) => e.venue?.id === Number(m[1]));
  return undefined;
};
