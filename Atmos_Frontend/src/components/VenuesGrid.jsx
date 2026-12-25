import { useState, useEffect, useCallback } from "react";
import { motion, useReducedMotion } from "framer-motion";
import { 
  MapPin, 
  Users, 
  Star, 
  Flame,
  ArrowRight,
  Building2,
  Ticket
} from "lucide-react";
import { api } from "../services/api";
import VenueDetailModal from "./VenueDetailModal";
import { cn } from "../utils/cn";

const BENTO_CLASSES = [
  "md:col-span-2 md:row-span-2 lg:col-span-2 lg:row-span-2", // 0: Large
  "md:col-span-1 md:row-span-1 lg:col-span-1 lg:row-span-1", // 1: Small
  "md:col-span-1 md:row-span-2 lg:col-span-1 lg:row-span-2", // 2: Tall
  "md:col-span-2 md:row-span-1 lg:col-span-2 lg:row-span-1", // 3: Wide
  "md:col-span-1 md:row-span-1 lg:col-span-1 lg:row-span-1", // 4: Small
  "md:col-span-1 md:row-span-2 lg:col-span-1 lg:row-span-2", // 5: Tall
];

export default function VenuesGrid() {
  const [venues, setVenues] = useState([]);
  const [selectedVenue, setSelectedVenue] = useState(null);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [loading, setLoading] = useState(true);
  const reduceMotion = useReducedMotion();

  useEffect(() => {
    const fetchVenues = async () => {
      try {
        setLoading(true);
        const data = await api.get('/venues');
        setVenues(data);
      } catch (error) {
        console.error("Failed to fetch venues:", error);
      } finally {
        setLoading(false);
      }
    };
    fetchVenues();
  }, []);

  const handleVenueClick = useCallback((venue) => {
    setSelectedVenue(venue);
    setIsModalOpen(true);
  }, []);

  return (
    <div className="w-full max-w-7xl mx-auto px-6 py-20 overflow-hidden">
      {/* Cinematic Header Section */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-12 mb-20">
        <div className="space-y-6">
          <div className="flex items-center gap-3">
             <div className="w-12 h-[1px] bg-chill-blue/50" />
             <span className="text-chill-blue text-[10px] font-bold uppercase tracking-[0.5em] font-display">Iconic Atmos Spaces</span>
          </div>
          <h2 className="text-5xl md:text-7xl font-display font-bold text-white tracking-tighter leading-[0.9]">
            The World's <br />
            <span className="text-transparent bg-clip-text bg-gradient-to-r from-chill-blue via-energy-pink to-energy-pink/50">
               Elite Venues.
            </span>
          </h2>
        </div>
        
        <div className="lg:max-w-md space-y-6">
           <p className="text-text-secondary text-lg leading-relaxed font-light italic">
             "Architecture is the frozen music of the sphere. We've curated only the most resonant stages for your journey."
           </p>
           <button className="flex items-center gap-2 text-white font-bold uppercase tracking-widest text-[10px] group border-b border-white/10 pb-2 hover:border-chill-blue transition-colors">
              Explore All Spaces <ArrowRight size={14} className="group-hover:translate-x-2 transition-transform" />
           </button>
        </div>
      </div>

      {/* Bento grid */}
      <div className="grid grid-cols-1 md:grid-cols-3 lg:grid-cols-4 gap-6 auto-rows-[260px] md:auto-rows-[300px] grid-flow-dense">
        {loading ? (
          Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className={cn("bg-clay-surface/10 rounded-[2.5rem] animate-pulse border border-white/5", BENTO_CLASSES[i % BENTO_CLASSES.length])} />
          ))
        ) : venues.length > 0 ? (
          venues.map((venue, index) => {
            const bentoClass = BENTO_CLASSES[index % BENTO_CLASSES.length];
            const isLarge = bentoClass.includes("row-span-2") && bentoClass.includes("col-span-2");
            
            return (
              // Each card fades in when it reaches the screen itself. Do not add a CSS transition for
              // opacity or transform here: it fights this animation and keeps the card invisible.
              <motion.div
                key={venue.id}
                initial={reduceMotion ? false : { opacity: 0, y: 32 }}
                whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, amount: 0.1 }}
                transition={{ duration: 0.5, ease: "easeOut" }}
                whileTap={{ scale: 0.97 }}
                onClick={() => handleVenueClick(venue)}
                className={cn(
                  "relative group cursor-pointer overflow-hidden rounded-[2.5rem] bg-clay-surface shadow-clay border border-white/5",
                  bentoClass
                )}
              >
                {/* Immersive Image Layer */}
                <div className="absolute inset-0 z-0">
                  <img 
                    src={venue.imageUrl || "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=1000&q=90"} 
                    alt={venue.name} 
                    loading="lazy"
                    className="w-full h-full object-cover transition-transform duration-700 group-hover:scale-110" 
                  />
                  <div className="absolute inset-0 bg-gradient-to-t from-void via-void/40 to-transparent opacity-90 transition-opacity group-hover:opacity-80" />
                </div>

                {/* Content Overlay */}
                <div className="absolute inset-0 z-10 p-8 md:p-10 flex flex-col justify-end">
                   {/* Always shown on touch screens, on hover with a mouse */}
                   <div className="flex flex-wrap gap-2 mb-6 transition duration-300 [@media(hover:hover)]:opacity-0 [@media(hover:hover)]:translate-y-5 [@media(hover:hover)]:group-hover:opacity-100 [@media(hover:hover)]:group-hover:translate-y-0">
                      <div className="bg-white/10 backdrop-blur-xl border border-white/20 px-4 py-1.5 rounded-full flex items-center gap-2 shadow-clay">
                         <Users size={14} className="text-white" />
                         <span className="text-[10px] font-bold text-white uppercase tracking-[0.2em]">{venue.capacity}</span>
                      </div>
                      <div className="bg-white/10 backdrop-blur-xl border border-white/20 px-4 py-1.5 rounded-full flex items-center gap-2 shadow-clay">
                         <Ticket size={14} className="text-white" />
                         <span className="text-[10px] font-bold text-white uppercase tracking-[0.2em]">Book Now</span>
                      </div>
                   </div>

                   <div className="space-y-2">
                      <div className="flex items-center gap-2 text-white/60 text-[10px] font-bold uppercase tracking-[0.3em]">
                         <MapPin size={14} />
                         <span className="truncate">{venue.address?.split(',')[0] || "Atmos District"}</span>
                      </div>
                      <h3 className={cn(
                        "font-display font-bold text-white leading-[1.1] transition-transform duration-500",
                        isLarge ? "text-3xl md:text-5xl" : "text-xl md:text-2xl"
                      )}>
                        {venue.name}
                      </h3>
                   </div>

                   {/* Floating Action Button */}
                   <div className="absolute top-8 right-8 md:top-10 md:right-10 transition duration-300 [@media(hover:hover)]:opacity-0 [@media(hover:hover)]:translate-x-10 [@media(hover:hover)]:group-hover:opacity-100 [@media(hover:hover)]:group-hover:translate-x-0">
                      <div className="w-14 h-14 rounded-full bg-white flex items-center justify-center text-void shadow-clay hover:scale-105 transition-transform active:scale-95">
                         <ArrowRight size={28} />
                      </div>
                   </div>
                </div>
              </motion.div>
            );
          })
        ) : (
          <div className="col-span-full h-64 flex items-center justify-center bg-clay-surface/5 rounded-[3rem] border border-white/5 border-dashed">
             <div className="text-center space-y-4">
                <Building2 size={48} className="mx-auto text-white/5" />
                <p className="text-text-secondary font-display uppercase tracking-widest text-sm italic">"The stage is being set..."</p>
             </div>
          </div>
        )}
      </div>

      <VenueDetailModal 
        isOpen={isModalOpen} 
        onClose={() => setIsModalOpen(false)} 
        venue={selectedVenue} 
      />
    </div>
  );
}
