import { useEffect, useRef } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { Home, Compass, Ticket, User, LogOut } from "lucide-react";
import gsap from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";
import { cn } from "../utils/cn";
import { logout, getUser, isLoggedIn } from "../services/authStore";
import AtmosLogo from "./AtmosLogo";
import NotificationBell from "./NotificationBell";
import toast from "react-hot-toast";
import { useUI } from "../context/UIContext";

gsap.registerPlugin(ScrollTrigger);

export default function FloatingNav() {
  const { state, dispatch } = useUI();
  const { isAuthenticated } = state;
  const location = useLocation();
  const navigate = useNavigate();
  const pillRef = useRef(null);

  // No GSAP positioning used here to avoid conflicts with CSS centering
  useEffect(() => {
    // ScrollTrigger only for any non-positioning animations if needed
  }, []);

  useEffect(() => {
    // Sync auth state in Context on mount/location change
    const logged = isLoggedIn();
    if (logged !== isAuthenticated) {
        dispatch({ type: 'SET_AUTH', payload: { isAuthenticated: logged, user: getUser() } });
    }
  }, [location.pathname, isAuthenticated, dispatch]);

  const navItems = [
    { name: "Home", path: "/", icon: <Home size={22} /> },
    { name: "Discover", path: "/discover", icon: <Compass size={22} /> },
    { name: "Tickets", path: "/tickets", icon: <Ticket size={22} /> },
  ];

  return (
    <>
      <div className="md:hidden fixed top-0 left-0 right-0 z-50 flex items-center px-5 py-3 bg-void/80 backdrop-blur-md border-b border-white/5">
        <AtmosLogo size="sm" />
      </div>

      <div
        ref={pillRef}
        className="fixed bottom-[calc(1.5rem+env(safe-area-inset-bottom,0px))] left-1/2 -translate-x-1/2 md:bottom-auto md:top-6 z-50 will-change-transform"
      >
        <div className="flex items-center gap-3 bg-clay-surface rounded-full shadow-clay px-5 py-2.5 border border-white/5">
          <div className="hidden md:flex items-center pr-3 border-r border-white/10">
            <AtmosLogo size="sm" />
          </div>

          {navItems.map((item) => {
            const isActive = location.pathname === item.path;
            return (
              <Link
                key={item.name}
                to={item.path}
                className={cn(
                  "p-2 rounded-full transition-all duration-300 flex items-center gap-1.5",
                  isActive ? "text-chill-blue drop-shadow-[0_0_8px_rgba(0,240,255,0.8)]" : "text-text-secondary hover:text-text-primary"
                )}
                title={item.name}
              >
                {item.icon}
                {isActive && <span className="hidden md:inline text-xs font-medium">{item.name}</span>}
              </Link>
            );
          })}

          <div className="w-px h-5 bg-white/10 mx-1" />

          {isAuthenticated && <NotificationBell />}

          <button
            onClick={() => isAuthenticated ? navigate('/dashboard') : dispatch({ type: 'SET_AUTH_MODAL', payload: true })}
            className={cn("p-2 rounded-full transition-all duration-300", location.pathname === "/dashboard" ? "text-energy-pink" : "text-text-secondary hover:text-energy-pink")}
          >
            <User size={22} />
          </button>

          {isAuthenticated && (
            <button
              onClick={() => { logout(); dispatch({ type: 'LOGOUT' }); navigate('/'); toast.success("Signed out successfully."); }}
              className="p-2 rounded-full text-text-secondary hover:text-energy-pink transition-all duration-300"
            >
              <LogOut size={22} />
            </button>
          )}
        </div>
      </div>
    </>
  );
}
