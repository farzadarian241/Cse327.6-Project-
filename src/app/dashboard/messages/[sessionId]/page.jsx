"use client";

import React, { useState, useEffect, useCallback, useRef } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import {
  ArrowLeft,
  Send,
  ShieldCheck,
  Phone,
  Mail,
  MapPin,
  Home,
  Lock,
  Unlock,
  Package,
  Loader2,
  AlertCircle,
  CheckCircle2,
  RefreshCw,
  MessageSquare,
  ShoppingBag,
  FileText,
  Star,
  X,
  ExternalLink,
  ShoppingCart,
} from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import Badge from "@/components/shared/Badge";
import StarRating from "@/components/shared/StarRating";

function formatBDT(value) {
  const num = Number(value);
  if (!Number.isFinite(num)) return "৳0";
  return `৳${Math.round(num).toLocaleString("en-US")}`;
}

function formatTime(iso) {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString("en-US", {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function resolveImage(listing) {
  if (!listing) return "/uploads/defaults/laptop.jpg";
  const direct = listing.image_url || listing.imageUrl;
  if (direct) return direct;
  if (Array.isArray(listing.images) && listing.images.length > 0) {
    return listing.images[0]?.image_url || listing.images[0]?.imageUrl || listing.images[0];
  }
  const cat = (listing.category || "").toLowerCase();
  if (cat.includes("elect")) return "/uploads/defaults/laptop.jpg";
  if (cat.includes("furn")) return "/uploads/defaults/study-desk.jpg";
  if (cat.includes("cloth")) return "/uploads/defaults/winter-jacket.jpg";
  return "/uploads/defaults/laptop.jpg";
}

export default function DirectChatPage() {
  const params = useParams();
  const sessionId = params?.sessionId;
  const { user, loading: authLoading } = useAuth();

  const [chatData, setChatData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [errorState, setErrorState] = useState(null); // { status, message }

  const [messageText, setMessageText] = useState("");
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState("");

  // Handover & Review actions
  const [completingOrder, setCompletingOrder] = useState(false);
  const [actionToast, setActionToast] = useState(null); // { type, text }
  const [reviewModalOpen, setReviewModalOpen] = useState(false);
  const [reviewRating, setReviewRating] = useState(5);
  const [reviewFeedback, setReviewFeedback] = useState("");
  const [reviewSubmitting, setReviewSubmitting] = useState(false);
  const [reviewError, setReviewError] = useState("");
  const [hasReviewedLocal, setHasReviewedLocal] = useState(false);

  const messagesEndRef = useRef(null);
  const prevMsgCountRef = useRef(0);

  const showToast = useCallback((type, text) => {
    setActionToast({ type, text });
    setTimeout(() => {
      setActionToast((prev) => (prev && prev.text === text ? null : prev));
    }, 4500);
  }, []);

  const fetchChat = useCallback(
    async ({ silent = false } = {}) => {
      if (!sessionId || !user) return;
      if (!silent) {
        setLoading(true);
        setErrorState(null);
      }

      try {
        const res = await fetch(`/api/chat/${encodeURIComponent(sessionId)}`, {
          cache: "no-store",
        });
        const data = await res.json().catch(() => ({}));

        if (res.status === 401) {
          setErrorState({
            status: 401,
            message: data.message || "Please sign in to access this Direct Chat.",
          });
          return;
        }
        if (res.status === 403) {
          setErrorState({
            status: 403,
            message:
              data.message ||
              "Access Denied. Only the matched buyer and seller for this accepted deal may view this Direct Chat.",
          });
          return;
        }
        if (res.status === 404) {
          setErrorState({
            status: 404,
            message:
              data.message ||
              "Direct Chat not found or not unlocked yet. Direct Chat unlocks once an offer is accepted.",
          });
          return;
        }
        if (!res.ok) {
          throw new Error(
            data.message || data.error || `Unable to load chat (HTTP ${res.status}).`
          );
        }

        setChatData(data);
        setErrorState(null);
      } catch (err) {
        if (!silent) {
          setErrorState({
            status: 500,
            message: err.message || "Network error while loading Direct Chat.",
          });
        }
      } finally {
        if (!silent) {
          setLoading(false);
        }
      }
    },
    [sessionId, user]
  );

  useEffect(() => {
    if (authLoading) return;
    if (!user) {
      setLoading(false);
      return;
    }
    fetchChat();
  }, [authLoading, user, fetchChat]);

  // Periodic polling every 5 seconds while authorized
  useEffect(() => {
    if (!user || !sessionId || errorState) return;
    const timer = setInterval(() => {
      fetchChat({ silent: true });
    }, 5000);
    return () => clearInterval(timer);
  }, [user, sessionId, errorState, fetchChat]);

  // Normalize messages array and auto-scroll when count increases
  const rawMessages = Array.isArray(chatData?.messages) ? chatData.messages : [];

  useEffect(() => {
    if (rawMessages.length > prevMsgCountRef.current) {
      messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
    }
    prevMsgCountRef.current = rawMessages.length;
  }, [rawMessages.length]);

  const handleSendMessage = async (e) => {
    e.preventDefault();
    const trimmed = messageText.trim();
    if (!trimmed || sending) return;

    setSending(true);
    setSendError("");
    try {
      const res = await fetch(`/api/chat/${encodeURIComponent(sessionId)}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ messageText: trimmed }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Failed to send message.");
      }

      setMessageText("");
      await fetchChat({ silent: true });
    } catch (err) {
      setSendError(err.message || "Could not send message. Please try again.");
    } finally {
      setSending(false);
    }
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSendMessage(e);
    }
  };

  if (authLoading) {
    return (
      <div className="min-h-[420px] flex flex-col items-center justify-center gap-3">
        <Loader2 className="w-8 h-8 animate-spin text-brand-teal" />
        <p className="text-sm text-gray-600 font-medium">Loading Direct Chat...</p>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="max-w-lg mx-auto my-10 bg-white rounded-xl shadow-md border border-gray-200 overflow-hidden">
        <div className="bg-[#131921] text-white px-6 py-5 flex items-center gap-3">
          <div className="p-2.5 rounded-lg bg-[#232F3E] text-brand-amber">
            <Lock className="w-6 h-6" />
          </div>
          <div>
            <h1 className="text-lg font-bold">Sign In Required</h1>
            <p className="text-xs text-gray-300">
              Private Direct Chat &amp; Handover Hub
            </p>
          </div>
        </div>
        <div className="p-6 space-y-4">
          <p className="text-sm text-gray-600 leading-relaxed">
            Sign in with your HaatBodol account to access your unlocked deal chat, view verified
            peer contact details, and coordinate campus handover.
          </p>
          <Link
            href={`/login?redirect=/dashboard/messages/${encodeURIComponent(sessionId || "")}`}
            className="w-full inline-flex items-center justify-center gap-2 py-2.5 px-4 bg-brand-amber hover:bg-brand-amberHover text-white font-bold rounded-lg text-sm transition-colors shadow-sm"
          >
            <span>Sign In to Continue</span>
          </Link>
        </div>
      </div>
    );
  }

  if (loading && !chatData) {
    return (
      <div className="min-h-[420px] flex flex-col items-center justify-center gap-3">
        <Loader2 className="w-8 h-8 animate-spin text-brand-teal" />
        <p className="text-sm text-gray-600 font-medium">
          Loading deal details and messages...
        </p>
      </div>
    );
  }

  if (errorState) {
    return (
      <div className="max-w-xl mx-auto my-10 bg-white rounded-2xl shadow-md border border-rose-200 overflow-hidden">
        <div className="bg-[#131921] text-white px-6 py-4 flex items-center gap-3">
          <AlertCircle className="w-5 h-5 text-rose-400" />
          <h1 className="text-base font-bold">
            {errorState.status === 403
              ? "Access Denied (HTTP 403)"
              : errorState.status === 404
              ? "Direct Chat Unavailable (HTTP 404)"
              : "Unable to Open Direct Chat"}
          </h1>
        </div>
        <div className="p-6 space-y-4">
          <p className="text-sm text-gray-700 leading-relaxed">{errorState.message}</p>
          <div className="flex flex-wrap items-center gap-2.5">
            <Link
              href="/dashboard"
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-teal hover:bg-brand-tealHover text-white text-xs font-bold transition-colors"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>Back to Dashboard</span>
            </Link>
            <button
              type="button"
              onClick={() => fetchChat()}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-gray-100 hover:bg-gray-200 text-gray-800 text-xs font-semibold transition-colors"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              <span>Retry</span>
            </button>
          </div>
        </div>
      </div>
    );
  }

  // Normalize snake_case / camelCase payloads
  const session = chatData?.session || {};
  const listing = chatData?.listing || {};
  const peer = chatData?.peerContact || chatData?.peer_contact || {};
  const order = chatData?.order || null;

  const listingId = listing.listing_id ?? listing.listingId ?? session.listing_id ?? session.listingId;
  const listingTitle = listing.title || listing.listing_title || listing.listingTitle || `Listing #${listingId}`;
  const listingStatus = (listing.listing_status || listing.listingStatus || "RESERVED").toUpperCase();
  const pickupLocation = listing.pickup_location || listing.pickupLocation || "Dhaka Campus Area";

  const agreedPrice =
    order?.final_agreed_price ??
    order?.finalAgreedPrice ??
    session.current_offer_amount ??
    session.currentOfferAmount ??
    listing.current_asking_price ??
    listing.currentAskingPrice ??
    0;

  const sessionStatus = (session.session_status || session.sessionStatus || "ACCEPTED").toUpperCase();
  const roundCount = session.round_count ?? session.roundCount ?? 1;
  const buyerId = session.buyer_id ?? session.buyerId;
  const isBuyer = buyerId != null && Number(user.user_id) === Number(buyerId);

  const peerName = peer.full_name || peer.fullName || "Trading Partner";
  const peerPhone = peer.phone_number || peer.phoneNumber || "Not provided";
  const peerEmail = peer.email || "Not provided";
  const peerCampus = peer.campus_area || peer.campusArea || "Dhaka Campus";
  const peerAddress = peer.residential_address || peer.residentialAddress || peerCampus;
  const peerVerified = Boolean(peer.is_campus_verified ?? peer.isCampusVerified);
  const peerRating = Number(peer.average_rating ?? peer.averageRating ?? 0);
  const peerReviews = Number(peer.total_reviews ?? peer.totalReviews ?? 0);

  const orderId = order?.order_id ?? order?.orderId;
  const invoiceNumber = order?.invoice_number ?? order?.invoiceNumber;
  const deliveryStatus = (order?.delivery_status ?? order?.deliveryStatus ?? "PROCESSING").toUpperCase();
  const paymentStatus = (order?.payment_status ?? order?.paymentStatus ?? "PENDING").toUpperCase();
  const paymentMethod = order?.payment_method ?? order?.paymentMethod ?? "CASH_ON_HANDOVER";
  const deliveryMethod = order?.delivery_method ?? order?.deliveryMethod ?? "CAMPUS_MEETUP";
  const shippingAddress = order?.shipping_address ?? order?.shippingAddress;
  const alreadyReviewed =
    hasReviewedLocal || Boolean(order?.has_reviewed ?? order?.hasReviewed ?? order?.my_review);

  const handleCompleteOrder = async () => {
    if (!orderId || completingOrder) return;
    setCompletingOrder(true);
    try {
      const res = await fetch(`/api/orders/${encodeURIComponent(orderId)}/complete`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({}),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Failed to confirm handover.");
      }
      showToast("success", "Handover confirmed! Order marked as delivered and item sold.");
      await fetchChat({ silent: true });
    } catch (err) {
      showToast("error", err.message || "Could not mark order as completed.");
    } finally {
      setCompletingOrder(false);
    }
  };

  const handleSubmitReview = async (e) => {
    e.preventDefault();
    if (!orderId || reviewSubmitting) return;
    setReviewSubmitting(true);
    setReviewError("");
    try {
      const res = await fetch(`/api/orders/${encodeURIComponent(orderId)}/review`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          starRating: Number(reviewRating),
          feedbackText: reviewFeedback.trim(),
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Failed to submit review.");
      }
      setHasReviewedLocal(true);
      setReviewModalOpen(false);
      setReviewFeedback("");
      showToast("success", "Thank you! Your review has been published.");
      await fetchChat({ silent: true });
    } catch (err) {
      setReviewError(err.message || "Unable to submit review.");
    } finally {
      setReviewSubmitting(false);
    }
  };

  return (
    <div className="space-y-5 pb-10">
      {/* Top Bar */}
      <div className="bg-[#131921] text-white rounded-xl p-4 sm:p-5 shadow-md border border-[#232F3E] flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="space-y-1">
          <div className="flex items-center gap-2 flex-wrap">
            <MessageSquare className="w-5 h-5 text-brand-amber" />
            <h1 className="text-lg sm:text-xl font-bold tracking-tight">
              Direct Chat &amp; Handover Hub
            </h1>
            <span className="inline-flex items-center gap-1 text-[10px] font-black uppercase tracking-wider px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-400/40">
              <Unlock className="w-3 h-3" />
              <span>{sessionStatus} &middot; Contacts Unmasked</span>
            </span>
          </div>
          <p className="text-xs text-gray-300">
            Session #{sessionId} &middot; Round {roundCount} of 3 &middot; Agreed Price:{" "}
            <strong className="text-white tabular-nums">{formatBDT(agreedPrice)}</strong>
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={() => fetchChat({ silent: false })}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-[#232F3E] hover:bg-[#2a3749] border border-[#37475A] text-xs font-semibold text-gray-200 transition-colors"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Refresh</span>
          </button>
          <Link
            href="/dashboard"
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-brand-teal hover:bg-brand-tealHover text-white text-xs font-bold transition-colors"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Dashboard</span>
          </Link>
        </div>
      </div>

      {/* Toast */}
      {actionToast && (
        <div
          role="status"
          className={`p-3.5 rounded-xl border flex items-center justify-between gap-3 text-xs sm:text-sm shadow-sm ${
            actionToast.type === "error"
              ? "bg-rose-50 border-rose-200 text-rose-800"
              : "bg-teal-50 border-teal-200 text-teal-900"
          }`}
        >
          <div className="flex items-center gap-2">
            {actionToast.type === "error" ? (
              <AlertCircle className="w-4 h-4 text-rose-600 shrink-0" />
            ) : (
              <CheckCircle2 className="w-4 h-4 text-brand-teal shrink-0" />
            )}
            <span className="font-semibold">{actionToast.text}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionToast(null)}
            className="p-1 rounded hover:bg-black/5"
            aria-label="Dismiss notification"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Main 12-Col Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* LEFT COLUMN (4 cols): Listing Summary + Unmasked Peer Contact + Order/Checkout Hub */}
        <aside className="lg:col-span-4 space-y-4">
          {/* Listing Summary Card */}
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
            <div className="bg-[#232F3E] text-white px-4 py-3 flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider flex items-center gap-1.5">
                <Package className="w-3.5 h-3.5 text-brand-amber" />
                <span>Deal Item Summary</span>
              </span>
              <Badge size="xs">{listingStatus}</Badge>
            </div>
            <div className="p-4 flex gap-3.5 items-start">
              <Link
                href={`/listings/${listingId}`}
                className="w-20 h-20 rounded-lg border border-gray-200 bg-gray-50 p-1.5 shrink-0 flex items-center justify-center"
              >
                <img
                  src={resolveImage(listing)}
                  alt={listingTitle}
                  className="w-full h-full object-contain"
                />
              </Link>
              <div className="min-w-0 flex-1 space-y-1">
                <Link
                  href={`/listings/${listingId}`}
                  className="text-sm font-bold text-gray-900 hover:text-brand-teal line-clamp-2 inline-flex items-start gap-1"
                >
                  <span>{listingTitle}</span>
                  <ExternalLink className="w-3 h-3 shrink-0 mt-1 text-gray-400" />
                </Link>
                <p className="text-base font-black text-brand-teal tabular-nums">
                  {formatBDT(agreedPrice)}
                </p>
                <p className="text-[11px] text-gray-500 flex items-center gap-1 truncate">
                  <MapPin className="w-3 h-3 text-gray-400 shrink-0" />
                  <span className="truncate">{pickupLocation}</span>
                </p>
              </div>
            </div>
          </div>

          {/* Unmasked Peer Contact Card */}
          <div className="bg-white rounded-xl border-2 border-emerald-200 shadow-sm overflow-hidden">
            <div className="bg-emerald-700 text-white px-4 py-3 flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Unlock className="w-4 h-4 text-emerald-200" />
                <h2 className="text-xs font-bold uppercase tracking-wider">
                  Verified Peer Contact
                </h2>
              </div>
              <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-white/20">
                Unmasked
              </span>
            </div>

            <div className="p-4 space-y-3">
              <div className="flex items-start justify-between gap-2 pb-3 border-b border-gray-100">
                <div>
                  <div className="flex items-center gap-1.5 flex-wrap">
                    <h3 className="text-sm font-bold text-gray-900">{peerName}</h3>
                    {peerVerified && (
                      <Badge variant="campus-verified" size="xs">
                        Campus Verified
                      </Badge>
                    )}
                  </div>
                  <div className="mt-1">
                    <StarRating
                      rating={peerRating}
                      totalReviews={peerReviews}
                      size="xs"
                      showScore={true}
                      showCount={true}
                    />
                  </div>
                </div>
                {peer.role && (
                  <span className="text-[10px] font-bold uppercase px-2 py-0.5 rounded bg-gray-100 text-gray-700">
                    {peer.role}
                  </span>
                )}
              </div>

              <div className="space-y-2 text-xs">
                <div className="flex items-start gap-2.5 p-2.5 rounded-lg bg-emerald-50/70 border border-emerald-100">
                  <Phone className="w-4 h-4 text-emerald-700 shrink-0 mt-0.5" />
                  <div className="min-w-0">
                    <span className="block text-[10px] font-bold uppercase text-gray-500">
                      Phone Number
                    </span>
                    <a
                      href={`tel:${peerPhone}`}
                      className="font-bold text-gray-900 hover:text-brand-teal break-all"
                    >
                      {peerPhone}
                    </a>
                  </div>
                </div>

                <div className="flex items-start gap-2.5 p-2.5 rounded-lg bg-gray-50 border border-gray-200">
                  <Mail className="w-4 h-4 text-brand-teal shrink-0 mt-0.5" />
                  <div className="min-w-0">
                    <span className="block text-[10px] font-bold uppercase text-gray-500">
                      Email Address
                    </span>
                    <a
                      href={`mailto:${peerEmail}`}
                      className="font-semibold text-gray-900 hover:text-brand-teal break-all"
                    >
                      {peerEmail}
                    </a>
                  </div>
                </div>

                <div className="flex items-start gap-2.5 p-2.5 rounded-lg bg-gray-50 border border-gray-200">
                  <MapPin className="w-4 h-4 text-brand-amber shrink-0 mt-0.5" />
                  <div className="min-w-0">
                    <span className="block text-[10px] font-bold uppercase text-gray-500">
                      Campus Area
                    </span>
                    <span className="font-semibold text-gray-900">{peerCampus}</span>
                  </div>
                </div>

                <div className="flex items-start gap-2.5 p-2.5 rounded-lg bg-gray-50 border border-gray-200">
                  <Home className="w-4 h-4 text-brand-teal shrink-0 mt-0.5" />
                  <div className="min-w-0">
                    <span className="block text-[10px] font-bold uppercase text-gray-500">
                      Residential / Handover Address
                    </span>
                    <span className="font-semibold text-gray-900 break-words">
                      {peerAddress}
                    </span>
                  </div>
                </div>
              </div>

              <div className="p-2.5 rounded-lg bg-[#232F3E] text-gray-200 text-[11px] flex items-start gap-2 leading-snug">
                <ShieldCheck className="w-4 h-4 text-teal-400 shrink-0 mt-0.5" />
                <span>
                  Meet in a well-lit public campus hub during daylight and verify item condition
                  before confirming handover.
                </span>
              </div>
            </div>
          </div>

          {/* Linked Order & Handover Actions Card */}
          <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
            <div className="bg-[#232F3E] text-white px-4 py-3 flex items-center gap-2">
              <ShoppingBag className="w-4 h-4 text-brand-amber" />
              <h2 className="text-xs font-bold uppercase tracking-wider">
                Order &amp; Handover Status
              </h2>
            </div>

            <div className="p-4 space-y-3">
              {order ? (
                <>
                  <div className="flex items-center justify-between gap-2 pb-2 border-b border-gray-100">
                    <span className="inline-flex items-center gap-1 font-mono text-xs font-bold bg-[#131921] text-white px-2 py-0.5 rounded">
                      <FileText className="w-3 h-3 text-brand-amber" />
                      {invoiceNumber || `Order #${orderId}`}
                    </span>
                    <span className="text-sm font-black text-gray-900 tabular-nums">
                      {formatBDT(agreedPrice)}
                    </span>
                  </div>

                  <div className="grid grid-cols-2 gap-2 text-[11px]">
                    <div className="p-2 rounded bg-gray-50 border border-gray-200">
                      <span className="block text-gray-500">Payment</span>
                      <span className="font-bold text-gray-900">
                        {paymentStatus} ({paymentMethod.replace(/_/g, " ")})
                      </span>
                    </div>
                    <div className="p-2 rounded bg-gray-50 border border-gray-200">
                      <span className="block text-gray-500">Delivery</span>
                      <span className="font-bold text-gray-900">
                        {deliveryStatus.replace(/_/g, " ")} ({deliveryMethod.replace(/_/g, " ")})
                      </span>
                    </div>
                  </div>

                  {shippingAddress && (
                    <p className="text-[11px] text-gray-600">
                      <strong className="text-gray-800">Handover Address:</strong>{" "}
                      {shippingAddress}
                    </p>
                  )}

                  <div className="space-y-2 pt-1">
                    {deliveryStatus !== "DELIVERED" ? (
                      <button
                        type="button"
                        onClick={handleCompleteOrder}
                        disabled={completingOrder}
                        className="w-full py-2.5 px-4 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold flex items-center justify-center gap-1.5 shadow-sm transition-colors disabled:opacity-60"
                      >
                        {completingOrder ? (
                          <>
                            <Loader2 className="w-4 h-4 animate-spin" />
                            <span>Confirming Handover...</span>
                          </>
                        ) : (
                          <>
                            <CheckCircle2 className="w-4 h-4" />
                            <span>Confirm Handover / Mark Completed</span>
                          </>
                        )}
                      </button>
                    ) : !alreadyReviewed ? (
                      <button
                        type="button"
                        onClick={() => {
                          setReviewRating(5);
                          setReviewFeedback("");
                          setReviewError("");
                          setReviewModalOpen(true);
                        }}
                        className="w-full py-2.5 px-4 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold flex items-center justify-center gap-1.5 shadow-sm transition-colors"
                      >
                        <Star className="w-4 h-4" />
                        <span>Rate User</span>
                      </button>
                    ) : (
                      <div className="p-2.5 rounded-lg bg-emerald-50 border border-emerald-200 text-xs font-semibold text-emerald-800 flex items-center gap-2">
                        <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
                        <span>Handover completed and review submitted.</span>
                      </div>
                    )}
                  </div>
                </>
              ) : isBuyer ? (
                <div className="space-y-3">
                  <p className="text-xs text-gray-600 leading-relaxed">
                    Your offer has been accepted and locked at{" "}
                    <strong className="text-gray-900">{formatBDT(agreedPrice)}</strong>. Complete
                    checkout to generate your invoice and finalize the handover order.
                  </p>
                  <div className="flex flex-col sm:flex-row gap-2">
                    <Link
                      href="/checkout"
                      className="flex-1 py-2.5 px-3 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold flex items-center justify-center gap-1.5 shadow-sm transition-colors"
                    >
                      <ShoppingBag className="w-3.5 h-3.5" />
                      <span>Proceed to Checkout</span>
                    </Link>
                    <Link
                      href="/cart"
                      className="py-2.5 px-3 rounded-lg bg-gray-100 hover:bg-gray-200 text-gray-800 text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors"
                    >
                      <ShoppingCart className="w-3.5 h-3.5" />
                      <span>Cart</span>
                    </Link>
                  </div>
                </div>
              ) : (
                <div className="p-3 rounded-lg bg-amber-50 border border-amber-200 text-xs text-amber-900 leading-relaxed">
                  <strong>Awaiting Buyer Checkout:</strong> Once the buyer places the order from
                  their cart, the invoice and handover completion controls will appear here.
                </div>
              )}
            </div>
          </div>
        </aside>

        {/* RIGHT COLUMN (8 cols): Live Chat Thread */}
        <section className="lg:col-span-8 bg-white rounded-xl border border-gray-200 shadow-sm flex flex-col h-[620px] overflow-hidden">
          <div className="bg-[#232F3E] text-white px-5 py-3.5 flex items-center justify-between gap-2 shrink-0">
            <div className="flex items-center gap-2">
              <MessageSquare className="w-4 h-4 text-brand-amber" />
              <h2 className="text-sm font-bold">Messages with {peerName}</h2>
            </div>
            <span className="text-[11px] text-gray-300">Auto-refreshes every 5s</span>
          </div>

          {/* Message Feed */}
          <div className="flex-1 overflow-y-auto p-4 sm:p-5 space-y-3 bg-[#F3F4F6]">
            {rawMessages.length === 0 ? (
              <div className="h-full flex flex-col items-center justify-center text-center px-4">
                <MessageSquare className="w-10 h-10 text-gray-300 mb-2" />
                <p className="text-sm font-bold text-gray-700">No messages yet</p>
                <p className="text-xs text-gray-500 mt-1 max-w-sm">
                  Send a message below to coordinate your campus meetup time and exact handover
                  spot.
                </p>
              </div>
            ) : (
              rawMessages.map((msg, idx) => {
                const msgId = msg.message_id ?? msg.messageId ?? idx;
                const senderId = msg.sender_id ?? msg.senderId;
                const isOwn = senderId != null && Number(senderId) === Number(user.user_id);
                const text = msg.message_text ?? msg.messageText ?? "";
                const sentAt = msg.sent_at ?? msg.sentAt;
                const senderName =
                  msg.sender_name ?? msg.senderName ?? (isOwn ? user.full_name : peerName);

                return (
                  <div
                    key={msgId}
                    className={`flex flex-col ${isOwn ? "items-end" : "items-start"}`}
                  >
                    <div
                      className={`max-w-[82%] sm:max-w-[75%] rounded-2xl px-4 py-2.5 shadow-sm text-sm leading-relaxed ${
                        isOwn
                          ? "bg-brand-teal text-white rounded-br-sm"
                          : "bg-white text-gray-800 border border-gray-200 rounded-bl-sm"
                      }`}
                    >
                      <div
                        className={`text-[10px] font-bold mb-1 ${
                          isOwn ? "text-teal-100" : "text-gray-500"
                        }`}
                      >
                        {isOwn ? "You" : senderName}
                      </div>
                      <p className="whitespace-pre-wrap break-words">{text}</p>
                    </div>
                    {sentAt && (
                      <span className="text-[10px] text-gray-400 mt-1 px-1">
                        {formatTime(sentAt)}
                      </span>
                    )}
                  </div>
                );
              })
            )}
            <div ref={messagesEndRef} />
          </div>

          {/* Composer */}
          <form
            onSubmit={handleSendMessage}
            className="p-3 sm:p-4 bg-white border-t border-gray-200 space-y-2 shrink-0"
          >
            {sendError && (
              <div className="px-3 py-1.5 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium flex items-center gap-1.5">
                <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                <span>{sendError}</span>
              </div>
            )}
            <div className="flex items-end gap-2">
              <textarea
                rows={2}
                value={messageText}
                onChange={(e) => setMessageText(e.target.value)}
                onKeyDown={handleKeyDown}
                placeholder={`Write a message to ${peerName} (Enter to send, Shift+Enter for new line)...`}
                disabled={sending}
                className="flex-1 px-3.5 py-2.5 text-sm border border-gray-300 rounded-xl focus:outline-none focus:ring-2 focus:ring-brand-teal resize-none disabled:bg-gray-50"
              />
              <button
                type="submit"
                disabled={sending || !messageText.trim()}
                className="h-11 px-4 sm:px-5 rounded-xl bg-brand-amber hover:bg-brand-amberHover text-white text-xs sm:text-sm font-bold inline-flex items-center gap-1.5 shadow-sm transition-colors disabled:opacity-50"
              >
                {sending ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Send className="w-4 h-4" />
                )}
                <span>Send</span>
              </button>
            </div>
          </form>
        </section>
      </div>

      {/* Review Modal */}
      {reviewModalOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-labelledby="chat-review-modal-title"
        >
          <div className="bg-white rounded-2xl shadow-2xl border border-gray-200 w-full max-w-md overflow-hidden">
            <div className="bg-[#131921] text-white px-5 py-4 flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Star className="w-4 h-4 text-brand-amber fill-brand-amber" />
                <h2 id="chat-review-modal-title" className="text-sm font-bold">
                  Rate {peerName}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => !reviewSubmitting && setReviewModalOpen(false)}
                className="p-1 rounded hover:bg-white/10 text-gray-300 hover:text-white"
                aria-label="Close review modal"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <form onSubmit={handleSubmitReview} className="p-5 space-y-4">
              <div>
                <label className="block text-xs font-bold text-gray-800 mb-2">
                  Select Star Rating (1–5)
                </label>
                <StarRating
                  rating={reviewRating}
                  interactive={true}
                  onChange={setReviewRating}
                  size="lg"
                  showScore={true}
                  showCount={false}
                />
              </div>

              <div>
                <label
                  htmlFor="chat-review-feedback"
                  className="block text-xs font-bold text-gray-800 mb-1.5"
                >
                  Feedback (Optional)
                </label>
                <textarea
                  id="chat-review-feedback"
                  rows={3}
                  value={reviewFeedback}
                  onChange={(e) => setReviewFeedback(e.target.value)}
                  placeholder="Share how the communication and campus handover went..."
                  maxLength={500}
                  className="w-full px-3 py-2 text-sm border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-brand-teal resize-none"
                />
              </div>

              {reviewError && (
                <div className="p-2.5 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
                  {reviewError}
                </div>
              )}

              <div className="flex items-center justify-end gap-2 pt-2 border-t border-gray-100">
                <button
                  type="button"
                  onClick={() => setReviewModalOpen(false)}
                  disabled={reviewSubmitting}
                  className="px-4 py-2 rounded-lg bg-gray-100 hover:bg-gray-200 text-gray-700 text-xs font-semibold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={reviewSubmitting}
                  className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-teal hover:bg-brand-tealHover text-white text-xs font-bold shadow-sm disabled:opacity-60"
                >
                  {reviewSubmitting ? (
                    <>
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      <span>Submitting...</span>
                    </>
                  ) : (
                    <span>Submit Review</span>
                  )}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
