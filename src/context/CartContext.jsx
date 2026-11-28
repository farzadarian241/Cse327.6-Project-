"use client";

import React, {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  useRef,
} from "react";
import { useAuth } from "@/context/AuthContext";

const CartContext = createContext(null);
const GUEST_CART_KEY = "haatbodol_cart";

function toNumeric(value, fallback = 0) {
  const num = Number(value);
  return Number.isFinite(num) ? num : fallback;
}

function normalizeCartItem(raw) {
  if (!raw || typeof raw !== "object") return null;
  const listingId = Number(raw.listing_id ?? raw.listingId ?? raw.id);
  if (!Number.isFinite(listingId) || listingId <= 0) return null;

  const agreedRaw = raw.agreed_price ?? raw.agreedPrice;
  const agreedPrice =
    agreedRaw !== undefined && agreedRaw !== null && Number.isFinite(Number(agreedRaw))
      ? Number(agreedRaw)
      : null;

  const askingRaw =
    raw.current_asking_price ??
    raw.currentAskingPrice ??
    raw.asking_price ??
    raw.askingPrice ??
    raw.price ??
    agreedPrice ??
    0;

  const currentAskingPrice = toNumeric(askingRaw, agreedPrice ?? 0);
  const effectivePrice = agreedPrice !== null ? agreedPrice : currentAskingPrice;

  const sessionRaw = raw.session_id ?? raw.sessionId;
  const sessionId =
    sessionRaw !== undefined && sessionRaw !== null && Number.isFinite(Number(sessionRaw))
      ? Number(sessionRaw)
      : null;

  return {
    ...raw,
    cart_item_id: raw.cart_item_id ?? raw.cartItemId ?? null,
    listing_id: listingId,
    title: raw.title || raw.listing_title || raw.listingTitle || "Untitled Listing",
    category: raw.category || raw.listing_category || raw.listingCategory || "General",
    original_price: toNumeric(raw.original_price ?? raw.originalPrice, 0),
    current_asking_price: currentAskingPrice,
    agreed_price: agreedPrice,
    price: effectivePrice,
    session_id: sessionId,
    image_url:
      raw.image_url ||
      raw.imageUrl ||
      raw.listing_image_url ||
      raw.listingImageUrl ||
      null,
    pickup_location: raw.pickup_location || raw.pickupLocation || "",
    item_condition: raw.item_condition || raw.itemCondition || raw.condition || "Good",
    condition: raw.condition || raw.item_condition || raw.itemCondition || "Good",
    seller_name: raw.seller_name || raw.sellerName || "",
    listing_status: raw.listing_status || raw.listingStatus || "AVAILABLE",
    added_at: raw.added_at || raw.addedAt || null,
  };
}

function extractCartList(data) {
  const rawList = Array.isArray(data)
    ? data
    : Array.isArray(data?.items)
    ? data.items
    : Array.isArray(data?.cartItems)
    ? data.cartItems
    : Array.isArray(data?.cart)
    ? data.cart
    : [];

  return rawList.map(normalizeCartItem).filter(Boolean);
}

export function CartProvider({ children }) {
  const { user, loading: authLoading } = useAuth();
  const [items, setItems] = useState([]);
  const [sellerGroups, setSellerGroups] = useState([]);
  const [cartSummary, setCartSummary] = useState(null);
  const [loading, setLoading] = useState(false);
  const [isGuestInitialized, setIsGuestInitialized] = useState(false);
  const prevUserIdRef = useRef(null);

  const readGuestCart = useCallback(() => {
    try {
      const saved = localStorage.getItem(GUEST_CART_KEY);
      if (!saved) return [];
      const parsed = JSON.parse(saved);
      if (!Array.isArray(parsed)) return [];
      return parsed.map(normalizeCartItem).filter(Boolean);
    } catch (err) {
      console.warn("Failed to read cart from localStorage:", err);
      return [];
    }
  }, []);

  const writeGuestCart = useCallback((nextItems) => {
    try {
      localStorage.setItem(GUEST_CART_KEY, JSON.stringify(nextItems));
    } catch (err) {
      console.warn("Failed to save cart to localStorage:", err);
    }
  }, []);

  const refreshCart = useCallback(async () => {
    if (!user) {
      const guestItems = readGuestCart();
      setItems(guestItems);
      setIsGuestInitialized(true);
      return guestItems;
    }

    setLoading(true);
    try {
      const res = await fetch("/api/cart", {
        cache: "no-store",
        credentials: "include",
      });

      if (res.ok) {
        const data = await res.json().catch(() => ({}));
        const normalized = extractCartList(data);
        setItems(normalized);
        setSellerGroups(Array.isArray(data.sellerGroups) ? data.sellerGroups : []);
        setCartSummary(data.cartSummary || null);
        return normalized;
      }

      if (res.status === 401 || res.status === 403) {
        const guestItems = readGuestCart();
        setItems(guestItems);
        return guestItems;
      }

      // Graceful fallback if backend cart endpoint is unavailable
      return items;
    } catch (err) {
      console.warn("Failed to sync cart with /api/cart:", err);
      return items;
    } finally {
      setLoading(false);
    }
  }, [user, readGuestCart]); // eslint-disable-line react-hooks/exhaustive-deps

  // Sync cart on auth state transitions
  useEffect(() => {
    if (authLoading) return;

    const currentUserId = user?.user_id ?? user?.userId ?? null;
    const prevUserId = prevUserIdRef.current;

    if (currentUserId) {
      prevUserIdRef.current = currentUserId;
      refreshCart();
    } else {
      if (prevUserId !== null) {
        // User just signed out: clear stale session cart
        setItems([]);
        try {
          localStorage.removeItem(GUEST_CART_KEY);
        } catch {}
      } else {
        setItems(readGuestCart());
      }
      prevUserIdRef.current = null;
      setIsGuestInitialized(true);
    }
  }, [user, authLoading, refreshCart, readGuestCart]);

  // Persist guest cart to localStorage when unauthenticated
  useEffect(() => {
    if (authLoading || user || !isGuestInitialized) return;
    writeGuestCart(items);
  }, [items, user, authLoading, isGuestInitialized, writeGuestCart]);

  const addToCart = useCallback(
    async (product) => {
      const normalized = normalizeCartItem(product);
      if (!normalized) return false;

      const listingId = normalized.listing_id;
      const alreadyExists = items.some((i) => i.listing_id === listingId);
      if (alreadyExists) return false;

      // Optimistic update so synchronous callers update immediately
      setItems((prev) => {
        if (prev.some((i) => i.listing_id === listingId)) return prev;
        return [...prev, normalized];
      });

      if (!user) {
        return true;
      }

      try {
        const payload = {
          listingId,
          listing_id: listingId,
        };
        if (normalized.agreed_price !== null) {
          payload.agreedPrice = normalized.agreed_price;
          payload.agreed_price = normalized.agreed_price;
        }

        const res = await fetch("/api/cart", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          credentials: "include",
          body: JSON.stringify(payload),
        });

        if (res.ok) {
          const data = await res.json().catch(() => ({}));
          const serverItems = extractCartList(data);
          setSellerGroups(Array.isArray(data.sellerGroups) ? data.sellerGroups : []);
          setCartSummary(data.cartSummary || null);
          if (serverItems.length > 0) {
            setItems(serverItems);
          } else {
            await refreshCart();
          }
          return true;
        }

        // Revert on explicit client/business rule error (e.g. own listing, unavailable)
        if (res.status >= 400 && res.status < 500) {
          setItems((prev) => prev.filter((i) => i.listing_id !== listingId));
          return false;
        }

        return true;
      } catch (err) {
        console.warn("Failed to add item to server cart:", err);
        return true;
      }
    },
    [items, user, refreshCart]
  );

  const removeFromCart = useCallback(
    async (listingId) => {
      const numericId = Number(listingId);
      setItems((prev) => prev.filter((i) => i.listing_id !== numericId));

      if (!user || !Number.isFinite(numericId)) return;

      try {
        const res = await fetch(`/api/cart/${numericId}`, {
          method: "DELETE",
          credentials: "include",
        });
        if (res.ok) {
          const data = await res.json().catch(() => null);
          if (data && (Array.isArray(data.items) || Array.isArray(data.cartItems))) {
            setItems(extractCartList(data));
            setSellerGroups(Array.isArray(data.sellerGroups) ? data.sellerGroups : []);
            setCartSummary(data.cartSummary || null);
          }
        }
      } catch (err) {
        console.warn("Failed to remove item from server cart:", err);
      }
    },
    [user]
  );

  const clearCart = useCallback(async () => {
    const previousItems = items;
    setItems([]);
    setSellerGroups([]);
    setCartSummary(null);
    try {
      localStorage.removeItem(GUEST_CART_KEY);
    } catch {}

    if (!user || previousItems.length === 0) return;

    try {
      const res = await fetch("/api/cart", {
        method: "DELETE",
        credentials: "include",
      });
      if (!res.ok && (res.status === 404 || res.status === 405)) {
        await Promise.all(
          previousItems.map((item) =>
            fetch(`/api/cart/${item.listing_id}`, {
              method: "DELETE",
              credentials: "include",
            }).catch(() => null)
          )
        );
      }
    } catch (err) {
      console.warn("Failed to clear server cart:", err);
    }
  }, [items, user]);

  const isInCart = useCallback(
    (listingId) => {
      const numericId = Number(listingId);
      return items.some((i) => i.listing_id === numericId);
    },
    [items]
  );

  const subtotal = items.reduce((sum, item) => {
    const effective =
      item.agreed_price !== null && item.agreed_price !== undefined
        ? Number(item.agreed_price)
        : Number(item.current_asking_price || item.price || 0);
    return sum + (Number.isFinite(effective) ? effective : 0);
  }, 0);

  return (
    <CartContext.Provider
      value={{
        items,
        cartItems: items,
        sellerGroups,
        cartSummary,
        itemCount: items.length,
        cartCount: items.length,
        subtotal,
        totalAmount: subtotal,
        loading,
        addToCart,
        removeFromCart,
        clearCart,
        refreshCart,
        isInCart,
      }}
    >
      {children}
    </CartContext.Provider>
  );
}

export function useCart() {
  const context = useContext(CartContext);
  if (!context) {
    throw new Error("useCart must be used within a CartProvider");
  }
  return context;
}
