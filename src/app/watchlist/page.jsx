"use client";

import React, { useState, useEffect, useCallback } from "react";
import Link from "next/link";
import {
  Heart,
  Sparkles,
  ArrowRight,
  Loader2,
  ShieldCheck,
  RefreshCw,
  Trash2,
  AlertCircle,
  Clock,
} from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import ProductCard from "@/components/listings/ProductCard";

export default function WatchlistPage() {
  const { user, loading: authLoading } = useAuth();
  const [watchlist, setWatchlist] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [removingId, setRemovingId] = useState(null);

  const fetchWatchlist = useCallback(async () => {
    if (!user) {
      setWatchlist([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const res = await fetch("/api/watchlist", {
        cache: "no-store",
        credentials: "include",
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          data.message || data.error || "Unable to load your saved watchlist."
        );
      }
      const list = Array.isArray(data)
        ? data
        : Array.isArray(data.watchlist)
        ? data.watchlist
        : Array.isArray(data.items)
        ? data.items
        : Array.isArray(data.listings)
        ? data.listings
        : [];
      setWatchlist(list);
    } catch (err) {
      setError(err.message || "Failed to fetch watchlist.");
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    if (!authLoading) {
      fetchWatchlist();
    }
  }, [authLoading, fetchWatchlist]);

  const handleRemove = async (listingId) => {
    if (removingId === listingId) return;
    setRemovingId(listingId);
    const previous = watchlist;
    setWatchlist((prev) => prev.filter((item) => item.listing_id !== listingId));
    try {
      const res = await fetch(`/api/watchlist/${listingId}`, {
        method: "DELETE",
        credentials: "include",
      });
      if (!res.ok) {
        setWatchlist(previous);
        const data = await res.json().catch(() => ({}));
        setError(data.message || data.error || "Failed to remove item from watchlist.");
      }
    } catch (err) {
      setWatchlist(previous);
      setError("Network error while removing item from watchlist.");
    } finally {
      setRemovingId(null);
    }
  };

  if (authLoading) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center p-4">
        <Loader2 className="w-8 h-8 text-brand-teal animate-spin mb-3" />
        <p className="text-sm font-semibold text-gray-700">Loading your watchlist...</p>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="min-h-[65vh] max-w-xl mx-auto px-4 py-12 flex items-center justify-center">
        <div className="w-full bg-white border border-gray-200 rounded-2xl p-8 shadow-sm text-center space-y-4">
          <div className="w-14 h-14 rounded-2xl bg-rose-50 border border-rose-200 flex items-center justify-center mx-auto text-rose-500">
            <Heart className="w-7 h-7" />
          </div>
          <h1 className="text-2xl font-black text-gray-900">Sign In to View Your Watchlist</h1>
          <p className="text-sm text-gray-600 leading-relaxed">
            Save campus deals to your Watchlist and receive instant notifications whenever an Auto-Drop Dutch Auction reduces the price by 5%.
          </p>
          <div className="flex flex-col sm:flex-row gap-3 justify-center pt-2">
            <Link
              href="/login?redirect=/watchlist"
              className="inline-flex items-center justify-center gap-2 px-6 py-3 bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold rounded-lg transition-colors shadow-sm"
            >
              <span>Sign In</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              href="/listings"
              className="inline-flex items-center justify-center gap-2 px-5 py-3 bg-gray-100 hover:bg-gray-200 text-gray-800 text-sm font-semibold rounded-lg transition-colors"
            >
              <span>Browse Marketplace</span>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const autoDropCount = watchlist.filter(
    (item) => item.auto_drop_enabled || item.decorators?.autoDropBadge?.active
  ).length;

  return (
    <div className="space-y-6 pb-12">
      {/* Header Banner */}
      <section className="bg-gradient-to-r from-[#131921] via-[#232F3E] to-[#134E4A] text-white rounded-2xl p-5 sm:p-6 shadow-md flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-[11px] text-teal-300 font-semibold uppercase tracking-wider mb-1">
            <Link href="/" className="hover:underline text-gray-300">
              Home
            </Link>
            <span className="text-gray-500">/</span>
            <span>Watchlist</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black tracking-tight flex items-center gap-2.5">
            <Heart className="w-7 h-7 text-rose-400 fill-rose-400" />
            <span>Saved Watchlist</span>
          </h1>
          <p className="text-xs sm:text-sm text-gray-300 mt-1">
            {loading
              ? "Loading your bookmarked listings..."
              : `${watchlist.length} saved ${watchlist.length === 1 ? "item" : "items"}${
                  autoDropCount > 0 ? ` • ${autoDropCount} tracking -5% Auto-Drop alerts` : ""
                }`}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5 self-start sm:self-center">
          <button
            type="button"
            onClick={fetchWatchlist}
            disabled={loading}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs font-semibold transition-colors disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
            <span>Refresh</span>
          </button>
          <Link
            href="/listings?autodrop=true"
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold shadow-sm transition-colors"
          >
            <Sparkles className="w-3.5 h-3.5" />
            <span>Auto-Drop Deals</span>
          </Link>
        </div>
      </section>

      {/* Auto-Drop Info Strip */}
      {watchlist.length > 0 && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl px-4 py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs text-amber-900">
          <div className="flex items-center gap-2">
            <Clock className="w-4 h-4 text-brand-amber flex-shrink-0" />
            <span>
              Items with an <strong>Auto-Drop</strong> badge automatically drop in price by{" "}
              <strong>5% every 7 days</strong> until reaching the seller&apos;s reserve floor—you will get an alert right in your header bell!
            </span>
          </div>
          <Link
            href="/dashboard?tab=watchlist"
            className="font-bold text-brand-teal hover:underline whitespace-nowrap"
          >
            Manage in Dashboard
          </Link>
        </div>
      )}

      {/* Error Banner */}
      {error && (
        <div className="bg-rose-50 border border-rose-200 rounded-xl p-4 flex items-center justify-between gap-3 text-rose-800 text-xs">
          <div className="flex items-center gap-2">
            <AlertCircle className="w-4 h-4 text-rose-600 flex-shrink-0" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={fetchWatchlist}
            className="px-3 py-1 rounded bg-rose-600 text-white font-bold hover:bg-rose-700"
          >
            Retry
          </button>
        </div>
      )}

      {/* Content */}
      {loading ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-5">
          {Array.from({ length: 3 }).map((_, idx) => (
            <div
              key={idx}
              className="bg-white border border-gray-200 rounded-lg overflow-hidden shadow-sm animate-pulse"
            >
              <div className="w-full aspect-[4/3] bg-gray-200" />
              <div className="p-4 space-y-2.5">
                <div className="h-4 bg-gray-200 rounded w-3/4" />
                <div className="h-4 bg-gray-200 rounded w-1/2" />
                <div className="h-8 bg-gray-200 rounded w-full mt-3" />
              </div>
            </div>
          ))}
        </div>
      ) : watchlist.length === 0 ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-10 sm:p-16 text-center shadow-sm">
          <div className="w-16 h-16 rounded-full bg-rose-50 border border-rose-200 flex items-center justify-center mx-auto mb-4 text-rose-400">
            <Heart className="w-8 h-8" />
          </div>
          <h2 className="text-xl font-bold text-gray-900 mb-1.5">
            Your Watchlist is Empty
          </h2>
          <p className="text-xs sm:text-sm text-gray-500 max-w-md mx-auto mb-6 leading-relaxed">
            Tap the heart icon on any listing to save it here and track Auto-Drop price reductions from verified campus sellers.
          </p>
          <div className="flex flex-wrap items-center justify-center gap-3">
            <Link
              href="/listings"
              className="inline-flex items-center gap-2 px-6 py-3 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold shadow-sm transition-colors"
            >
              <span>Browse Marketplace</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              href="/listings?autodrop=true"
              className="inline-flex items-center gap-2 px-5 py-3 rounded-lg bg-gray-100 hover:bg-gray-200 text-gray-800 text-sm font-semibold transition-colors"
            >
              <span>View Auto-Drop Deals</span>
            </Link>
          </div>
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-5">
          {watchlist.map((item) => (
            <div key={item.listing_id || item.watchlist_id} className="flex flex-col gap-2">
              <ProductCard
                listing={item}
                isWatchlisted={true}
                onWatchlistToggle={(id) => handleRemove(id)}
              />
              <button
                type="button"
                onClick={() => handleRemove(item.listing_id)}
                disabled={removingId === item.listing_id}
                className="w-full py-1.5 px-3 rounded-lg border border-gray-200 bg-white hover:bg-rose-50 hover:border-rose-200 text-xs font-semibold text-gray-600 hover:text-rose-600 flex items-center justify-center gap-1.5 transition-colors disabled:opacity-50"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>
                  {removingId === item.listing_id ? "Removing..." : "Remove from Watchlist"}
                </span>
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
