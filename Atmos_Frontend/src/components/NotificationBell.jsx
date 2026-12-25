import { useCallback, useEffect, useRef, useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { useLocation, useNavigate } from "react-router-dom";
import { Bell, Check, CheckCheck, CircleX, ClipboardList, ShieldCheck, Ticket, UserPlus } from "lucide-react";
import toast from "react-hot-toast";
import { api } from "../services/api";
import { getUser } from "../services/authStore";
import { useUI } from "../context/UIContext";
import { cn } from "../utils/cn";

// What each kind of notification looks like and which page it opens
const KINDS = {
  BOOKING: { icon: Ticket, color: "text-chill-blue", to: "/tickets" },
  CANCELLATION: { icon: CircleX, color: "text-energy-pink", to: "/dashboard?tab=bookings" },
  ORGANIZER_NOTIFICATION: { icon: ClipboardList, color: "text-chill-blue", to: "/dashboard?tab=bookings" },
  APPROVAL: { icon: ShieldCheck, color: "text-green-400", to: "/dashboard?tab=events" },
  REQUEST: { icon: UserPlus, color: "text-energy-orange", to: "/dashboard?tab=pending" },
};
const OTHER = { icon: Bell, color: "text-text-secondary", to: "/dashboard" };

// The server sends India time without a time zone
const toDate = (value) => new Date(/Z|[+-]\d\d:\d\d$/.test(value) ? value : `${value}+05:30`);

function timeAgo(value) {
  const date = toDate(value);
  const minutes = Math.floor((Date.now() - date) / 60000);
  if (minutes < 1) return "Just now";
  if (minutes < 60) return `${minutes} min ago`;
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} hr ago`;
  if (minutes < 48 * 60) return "Yesterday";
  return date.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
}

export default function NotificationBell() {
  const { state, dispatch } = useUI();
  const { notifications, unreadCount } = state;
  const [open, setOpen] = useState(false);
  const [failed, setFailed] = useState(false);
  const boxRef = useRef(null);
  const bellRef = useRef(null);
  const changes = useRef(0);
  const navigate = useNavigate();
  const { pathname } = useLocation();

  const load = useCallback(async () => {
    const user = getUser();
    if (!user) return;
    const before = changes.current;
    try {
      const [count, list] = await Promise.all([
        api.get(`/notifications/${user.id}/unread-count`),
        api.get(`/notifications/${user.id}`),
      ]);
      // Skip an answer that is older than what the user just did, or that belongs to someone who logged out
      if (before !== changes.current || getUser()?.id !== user.id) return;
      dispatch({ type: "SET_NOTIFICATIONS", payload: { count: count.count, list } });
      setFailed(false);
    } catch {
      setFailed(true);
    }
  }, [dispatch]);

  // Refresh on every page change, every minute, and when the user comes back to the tab
  useEffect(() => {
    const refresh = () => { if (!document.hidden) load(); };
    refresh();
    const timer = setInterval(refresh, 60000);
    document.addEventListener("visibilitychange", refresh);
    return () => { clearInterval(timer); document.removeEventListener("visibilitychange", refresh); };
  }, [load, pathname]);

  useEffect(() => {
    if (!open) return;
    const onPointer = (e) => { if (!boxRef.current?.contains(e.target)) setOpen(false); };
    const onKey = (e) => { if (e.key === "Escape") { setOpen(false); bellRef.current?.focus(); } };
    document.addEventListener("pointerdown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => { document.removeEventListener("pointerdown", onPointer); document.removeEventListener("keydown", onKey); };
  }, [open]);

  // Shows the change at once and undoes it if the server says no
  const save = async (action, endpoint) => {
    changes.current++;
    dispatch(action);
    try {
      await api.put(endpoint);
      changes.current++;
    } catch {
      changes.current++;
      toast.error("Could not mark as read. Please try again.");
      load();
    }
  };
  const markRead = (item) => { if (!item.isRead) save({ type: "MARK_READ", payload: item.id }, `/notifications/${item.id}/read`); };
  const markAllRead = () => save({ type: "MARK_ALL_READ" }, `/notifications/${getUser().id}/read-all`);

  const openItem = (item) => {
    markRead(item);
    setOpen(false);
    // The id makes a page that is already open load its data again
    navigate((KINDS[item.type] || OTHER).to, { state: { notice: item.id } });
  };

  return (
    <div className="relative" ref={boxRef}>
      <button
        ref={bellRef}
        type="button"
        onClick={() => { if (!open) load(); setOpen(!open); }}
        aria-label={unreadCount > 0 ? `Notifications, ${unreadCount} unread` : "Notifications"}
        aria-expanded={open}
        title="Notifications"
        className={cn("p-2 rounded-full transition-all duration-300 relative", open ? "text-chill-blue" : "text-text-secondary hover:text-white")}
      >
        <Bell size={22} fill={unreadCount > 0 ? "currentColor" : "none"} />
        {unreadCount > 0 && (
          <span className="absolute top-1 right-1 min-w-4 h-4 px-1 bg-energy-pink text-[10px] font-bold flex items-center justify-center rounded-full text-white ring-2 ring-clay-surface">
            {unreadCount > 9 ? "9+" : unreadCount}
          </span>
        )}
      </button>

      <AnimatePresence>
        {open && (
          <motion.div
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 8 }}
            transition={{ duration: 0.18 }}
            role="region"
            aria-label="Notifications"
            className="fixed bottom-[calc(100%+0.75rem)] left-1/2 -translate-x-1/2 w-[calc(100vw-2rem)] max-w-sm md:absolute md:bottom-auto md:top-full md:mt-4 md:left-auto md:right-0 md:translate-x-0 md:w-96 z-50 rounded-3xl overflow-hidden border border-white/10 bg-clay-surface shadow-2xl"
          >
            <div className="px-5 py-3 min-h-14 border-b border-white/10 flex justify-between items-center gap-3">
              <h2 className="text-base font-bold text-text-primary">Notifications</h2>
              {unreadCount > 0 && (
                <button type="button" onClick={markAllRead} className="flex items-center gap-1.5 py-2 text-xs font-bold text-chill-blue hover:text-white transition-colors">
                  <CheckCheck size={16} /> Mark all as read
                </button>
              )}
            </div>
            <ul data-lenis-prevent className="max-h-[min(26rem,60vh)] overflow-y-auto overscroll-contain [color-scheme:dark] [scrollbar-width:thin]">
              {notifications.length === 0 && (
                <li className="px-6 py-10 text-center text-sm text-text-secondary">
                  {failed ? "Could not load your notifications. Close this and try again." : "Nothing yet. Booking updates will show up here."}
                </li>
              )}
              {notifications.map((item) => {
                const { icon: Icon, color } = KINDS[item.type] || OTHER;
                return (
                  <li key={item.id} className={cn("flex items-stretch border-b border-white/5 last:border-0", !item.isRead && "bg-chill-blue/5")}>
                    <button type="button" onClick={() => openItem(item)} className="flex-1 min-w-0 flex gap-3 pl-5 pr-2 py-4 text-left hover:bg-white/5 transition-colors">
                      <Icon size={18} className={cn("mt-0.5 shrink-0", color)} />
                      <span className="min-w-0">
                        <span className={cn("block text-sm leading-snug break-words", item.isRead ? "text-text-secondary" : "text-text-primary font-medium")}>{item.message}</span>
                        <span className="block mt-1 text-xs text-text-secondary">
                          {!item.isRead && <span className="sr-only">Unread. </span>}{timeAgo(item.createdAt)}
                        </span>
                      </span>
                    </button>
                    {!item.isRead && (
                      <button type="button" onClick={() => markRead(item)} aria-label={`Mark as read: ${item.message}`} title="Mark as read" className="w-11 shrink-0 flex items-center justify-center text-text-secondary hover:text-chill-blue hover:bg-white/5 transition-colors">
                        <Check size={17} />
                      </button>
                    )}
                  </li>
                );
              })}
            </ul>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
