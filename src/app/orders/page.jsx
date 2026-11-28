"use client";

import React, { useState, useEffect, useCallback, useMemo } from "react";
import Link from "next/link";
import {
  ShoppingBag,
  FileText,
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Clock,
  MessageSquare,
  Star,
  Loader2,
  AlertCircle,
  RefreshCw,
  MapPin,
  CreditCard,
  Truck,
  X,
  PackageCheck,
} from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import Badge from "@/components/shared/Badge";

function formatBDT(amount) {
  const num = Number(amount);
  if (!Number.isFinite(num)) return "৳0";
  return `৳${Math.round(num).toLocaleString("en-US")}`;
}

function formatDate(isoString) {
  if (!isoString) return "—";
  const d = new Date(isoString);
  if (Number.isNaN(d.getTime())) return String(isoString);
  return d.toLocaleDateString("en-US", {
    year: "numeric",
    month: "short",
    day: "numeric",
  });
}

function resolveListingImage(order) {
  if (order?.listing_image_url) return order.listing_image_url;
  const cat = (order?.listing_category || "").toLowerCase();
  if (cat.includes("chair") || cat.includes("desk") || cat.includes("table") || cat.includes("shelf")) {
    return "/uploads/defaults/study-desk.jpg";
  }
  if (cat.includes("jacket") || cat.includes("hoodie") || cat.includes("sneaker") || cat.includes("kurta") || cat.includes("denim")) {
    return "/uploads/defaults/winter-jacket.jpg";
  }
  return "/uploads/defaults/laptop.jpg";
}

function StatusBadge({ label, type }) {
  const val = (label || "").toUpperCase();
  let cls = "bg-gray-100 text-gray-700 border-gray-200";
  if (val === "PAID" || val === "DELIVERED") {
    cls = "bg-emerald-50 text-emerald-800 border-emerald-200";
  } else if (val === "PROCESSING" || val === "READY_FOR_PICKUP") {
    cls = "bg-sky-50 text-sky-800 border-sky-200";
  } else if (val === "PENDING") {
    cls = "bg-amber-50 text-amber-800 border-amber-200";
  }
  return (
    <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-semibold border ${cls}`}>
      {type && <span className="opacity-75 font-normal">{type}:</span>}
      <span>{val.replace(/_/g, " ")}</span>
    </span>
  );
}

export default function OrderHistoryPage() {
  const { user, loading: authLoading } = useAuth();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [filterTab, setFilterTab] = useState("ALL");
  const [toast, setToast] = useState(null);
  const [completingOrderId, setCompletingOrderId] = useState(null);

  // Review Modal State
  const [reviewOrder, setReviewOrder] = useState(null);
  const [reviewRating, setReviewRating] = useState(5);
  const [reviewFeedback, setReviewFeedback] = useState("");
  const [reviewSubmitting, setReviewSubmitting] = useState(false);
  const [reviewError, setReviewError] = useState("");

  const showToast = useCallback((type, text) => {
    setToast({ type, text });
    setTimeout(() => {
      setToast((prev) => (prev && prev.text === text ? null : prev));
    }, 4500);
  }, []);

  const loadOrders = useCallback(async () => {
    if (!user) {
      setOrders([]);
      setLoading(false);
      return;
    }
    setLoading(true);
    setError("");
    try {
      const res = await fetch("/api/orders", {
        cache: "no-store",
        credentials: "include",
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Unable to fetch order history.");
      }
      setOrders(Array.isArray(data.orders) ? data.orders : []);
    } catch (err) {
      setError(err.message || "Failed to load order history.");
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    if (!authLoading) {
      loadOrders();
    }
  }, [authLoading, loadOrders]);

  const handleCompleteHandover = async (orderId) => {
    setCompletingOrderId(orderId);
    try {
      const res = await fetch(`/api/orders/${orderId}/complete`, {
        method: "PATCH",
        credentials: "include",
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Failed to confirm handover.");
      }
      showToast("success", "Handover confirmed! Order marked as DELIVERED.");
      await loadOrders();
    } catch (err) {
      showToast("error", err.message || "Unable to complete handover.");
    } finally {
      setCompletingOrderId(null);
    }
  };

  const openReviewModal = (order) => {
    setReviewOrder(order);
    setReviewRating(5);
    setReviewFeedback("");
    setReviewError("");
  };

  const handleSubmitReview = async (e) => {
    e.preventDefault();
    if (!reviewOrder) return;
    setReviewSubmitting(true);
    setReviewError("");
    try {
      const res = await fetch(`/api/orders/${reviewOrder.order_id}/review`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({
          starRating: reviewRating,
          star_rating: reviewRating,
          feedbackText: reviewFeedback.trim(),
          feedback_text: reviewFeedback.trim(),
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.error || "Failed to submit review.");
      }
      showToast("success", "Thank you! Your review has been saved.");
      setReviewOrder(null);
      await loadOrders();
    } catch (err) {
      setReviewError(err.message || "Could not submit review.");
    } finally {
      setReviewSubmitting(false);
    }
  };

  const stats = useMemo(() => {
    const purchased = orders.filter((o) => String(o.role_in_order).toUpperCase() === "BUYER");
    const sold = orders.filter((o) => String(o.role_in_order).toUpperCase() === "SELLER");
    const delivered = orders.filter((o) => String(o.delivery_status).toUpperCase() === "DELIVERED");
    const inProgress = orders.filter((o) => String(o.delivery_status).toUpperCase() !== "DELIVERED");
    const totalSpent = purchased.reduce((sum, o) => sum + (Number(o.final_agreed_price) || 0), 0);
    const totalEarned = sold.reduce((sum, o) => sum + (Number(o.final_agreed_price) || 0), 0);
    return {
      total: orders.length,
      purchasedCount: purchased.length,
      soldCount: sold.length,
      deliveredCount: delivered.length,
      inProgressCount: inProgress.length,
      totalSpent,
      totalEarned,
    };
  }, [orders]);

  const filteredOrders = useMemo(() => {
    return orders.filter((order) => {
      const role = String(order.role_in_order || "").toUpperCase();
      const delivery = String(order.delivery_status || "").toUpperCase();
      if (filterTab === "PURCHASED") return role === "BUYER";
      if (filterTab === "SOLD") return role === "SELLER";
      if (filterTab === "DELIVERED") return delivery === "DELIVERED";
      if (filterTab === "IN_PROGRESS") return delivery !== "DELIVERED";
      return true;
    });
  }, [orders, filterTab]);

  if (authLoading) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center p-4">
        <Loader2 className="w-8 h-8 text-brand-teal animate-spin mb-3" />
        <p className="text-sm font-semibold text-gray-700">Loading your order history...</p>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="bg-white border border-gray-200 rounded-2xl p-10 text-center shadow-sm max-w-xl mx-auto my-8">
        <ShoppingBag className="w-12 h-12 text-brand-teal mx-auto mb-3" />
        <h1 className="text-xl font-black text-gray-900 mb-2">Sign In to View Order History</h1>
        <p className="text-xs sm:text-sm text-gray-600 mb-6">
          Inspect all past purchases, sales, invoice numbers, handover confirmations, and ratings.
        </p>
        <Link
          href="/login?redirect=/orders"
          className="inline-flex items-center gap-2 px-6 py-3 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold shadow-sm transition-colors"
        >
          <span>Sign In</span>
          <ArrowRight className="w-4 h-4" />
        </Link>
      </div>
    );
  }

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
            <span>Order History</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black tracking-tight flex items-center gap-2.5">
            <ShoppingBag className="w-7 h-7 text-brand-amber" />
            <span>Your Order History</span>
          </h1>
          <p className="text-xs sm:text-sm text-gray-300 mt-1">
            Complete history of your campus purchases, sales, invoices, and mutual handover reviews.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Link
            href="/dashboard?tab=orders"
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs font-semibold transition-colors"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Dashboard</span>
          </Link>
          <button
            type="button"
            onClick={loadOrders}
            disabled={loading}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs font-semibold transition-colors disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
            <span>Refresh</span>
          </button>
        </div>
      </section>

      {toast && (
        <div
          className={`p-3.5 rounded-xl border text-xs font-semibold flex items-center justify-between gap-2 ${
            toast.type === "success"
              ? "bg-emerald-50 border-emerald-200 text-emerald-900"
              : "bg-rose-50 border-rose-200 text-rose-900"
          }`}
        >
          <span>{toast.text}</span>
          <button type="button" onClick={() => setToast(null)}>
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Summary KPI Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="bg-white border border-gray-200 rounded-xl p-4 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wide text-gray-500">Total Orders</p>
          <p className="text-2xl font-black text-gray-900 mt-1 tabular-nums">{stats.total}</p>
          <p className="text-[11px] text-gray-500 mt-0.5">{stats.deliveredCount} completed handovers</p>
        </div>
        <div className="bg-white border border-gray-200 rounded-xl p-4 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wide text-gray-500">Purchased</p>
          <p className="text-2xl font-black text-brand-teal mt-1 tabular-nums">{stats.purchasedCount}</p>
          <p className="text-[11px] text-gray-500 mt-0.5">Total spent: {formatBDT(stats.totalSpent)}</p>
        </div>
        <div className="bg-white border border-gray-200 rounded-xl p-4 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wide text-gray-500">Sold</p>
          <p className="text-2xl font-black text-brand-amber mt-1 tabular-nums">{stats.soldCount}</p>
          <p className="text-[11px] text-gray-500 mt-0.5">Total earned: {formatBDT(stats.totalEarned)}</p>
        </div>
        <div className="bg-white border border-gray-200 rounded-xl p-4 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wide text-gray-500">In Progress</p>
          <p className="text-2xl font-black text-sky-700 mt-1 tabular-nums">{stats.inProgressCount}</p>
          <p className="text-[11px] text-gray-500 mt-0.5">Awaiting handover confirmation</p>
        </div>
      </div>

      {/* Filter Tabs */}
      <div className="bg-white border border-gray-200 rounded-xl p-2 shadow-sm flex flex-wrap gap-1.5">
        {[
          { key: "ALL", label: `All Orders (${stats.total})` },
          { key: "PURCHASED", label: `Purchased (${stats.purchasedCount})` },
          { key: "SOLD", label: `Sold (${stats.soldCount})` },
          { key: "DELIVERED", label: `Delivered (${stats.deliveredCount})` },
          { key: "IN_PROGRESS", label: `In Progress (${stats.inProgressCount})` },
        ].map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => setFilterTab(tab.key)}
            className={`px-3.5 py-2 rounded-lg text-xs font-bold transition-colors ${
              filterTab === tab.key
                ? "bg-[#131921] text-white shadow-sm"
                : "text-gray-600 hover:bg-gray-100"
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-center gap-2">
          <AlertCircle className="w-4 h-4 flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-12 text-center shadow-sm">
          <Loader2 className="w-8 h-8 text-brand-teal animate-spin mx-auto mb-3" />
          <p className="text-sm font-semibold text-gray-700">Loading order records...</p>
        </div>
      ) : filteredOrders.length === 0 ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-12 text-center shadow-sm">
          <PackageCheck className="w-10 h-10 text-gray-400 mx-auto mb-3" />
          <h2 className="text-base font-bold text-gray-900">No Matching Orders</h2>
          <p className="text-xs text-gray-500 mt-1 mb-5">
            Orders you place or sell on HaatBodol will appear here with full invoice details.
          </p>
          <Link
            href="/listings"
            className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold"
          >
            <span>Browse Marketplace</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {filteredOrders.map((order) => {
            const isBuyer = String(order.role_in_order).toUpperCase() === "BUYER";
            const counterparty = isBuyer ? order.seller_name : order.buyer_name;
            const isDelivered = String(order.delivery_status).toUpperCase() === "DELIVERED";
            const isCompleting = completingOrderId === order.order_id;
            const hasReviewed = Boolean(order.has_reviewed ?? order.hasReviewed);

            return (
              <div
                key={order.order_id}
                className="bg-white border border-gray-200 rounded-2xl overflow-hidden shadow-sm"
              >
                {/* Top Invoice Strip */}
                <div className="px-5 py-3 bg-gray-50 border-b border-gray-200 flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center flex-wrap gap-2">
                    <span className="inline-flex items-center gap-1.5 font-mono text-xs font-bold bg-[#131921] text-white px-2.5 py-1 rounded">
                      <FileText className="w-3.5 h-3.5 text-brand-amber" />
                      {order.invoice_number}
                    </span>
                    <span
                      className={`text-[11px] font-bold px-2.5 py-0.5 rounded-full border ${
                        isBuyer
                          ? "bg-teal-50 text-brand-teal border-teal-200"
                          : "bg-amber-50 text-amber-800 border-amber-200"
                      }`}
                    >
                      {isBuyer ? "Purchased" : "Sold"}
                    </span>
                    <span className="text-xs text-gray-500 flex items-center gap-1">
                      <Clock className="w-3.5 h-3.5 text-gray-400" />
                      {formatDate(order.completed_at)}
                    </span>
                  </div>

                  <span className="text-lg font-black text-gray-900 tabular-nums">
                    {formatBDT(order.final_agreed_price)}
                  </span>
                </div>

                {/* Body */}
                <div className="p-5 flex flex-col sm:flex-row items-start gap-4">
                  <Link
                    href={`/listings/${order.listing_id}`}
                    className="w-full sm:w-24 h-24 rounded-xl bg-gray-50 border border-gray-200 overflow-hidden flex items-center justify-center flex-shrink-0"
                  >
                    <img
                      src={resolveListingImage(order)}
                      alt={order.listing_title || "Order item"}
                      className="w-full h-full object-contain p-1.5"
                    />
                  </Link>

                  <div className="flex-1 min-w-0 space-y-2">
                    <div className="flex flex-wrap items-center gap-2">
                      {order.listing_category && (
                        <span className="text-[11px] font-semibold bg-gray-100 text-gray-700 px-2 py-0.5 rounded">
                          {order.listing_category}
                        </span>
                      )}
                      {order.item_condition && (
                        <Badge variant="condition" size="xs">
                          {order.item_condition}
                        </Badge>
                      )}
                      <StatusBadge type="Payment" label={order.payment_status} />
                      <StatusBadge type="Delivery" label={order.delivery_status} />
                    </div>

                    <Link
                      href={`/listings/${order.listing_id}`}
                      className="block text-base font-bold text-gray-900 hover:text-brand-teal transition-colors"
                    >
                      {order.listing_title}
                    </Link>

                    <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 text-xs text-gray-600 pt-1">
                      <div>
                        <span className="text-gray-400">{isBuyer ? "Seller" : "Buyer"}: </span>
                        <strong className="text-gray-800">{counterparty}</strong>
                      </div>
                      <div className="flex items-center gap-1">
                        <CreditCard className="w-3.5 h-3.5 text-gray-400" />
                        <span>{String(order.payment_method || "").replace(/_/g, " ")}</span>
                      </div>
                      <div className="flex items-center gap-1">
                        <Truck className="w-3.5 h-3.5 text-gray-400" />
                        <span>{String(order.delivery_method || "").replace(/_/g, " ")}</span>
                      </div>
                    </div>

                    {order.shipping_address && (
                      <p className="text-xs text-gray-500 flex items-center gap-1">
                        <MapPin className="w-3.5 h-3.5 text-brand-teal flex-shrink-0" />
                        <span>{order.shipping_address}</span>
                      </p>
                    )}

                    {hasReviewed && order.my_star_rating && (
                      <div className="mt-2 p-2.5 rounded-lg bg-amber-50/70 border border-amber-200 text-xs text-amber-950">
                        <div className="flex items-center gap-1 font-bold">
                          <Star className="w-3.5 h-3.5 text-brand-amber fill-brand-amber" />
                          <span>Your Rating: {order.my_star_rating} / 5</span>
                        </div>
                        {order.my_feedback_text && (
                          <p className="text-[11px] text-amber-900 mt-0.5 italic">
                            &ldquo;{order.my_feedback_text}&rdquo;
                          </p>
                        )}
                      </div>
                    )}
                  </div>
                </div>

                {/* Actions Footer */}
                <div className="px-5 py-3 bg-gray-50/60 border-t border-gray-100 flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-3">
                    <Link
                      href={`/listings/${order.listing_id}`}
                      className="text-xs font-semibold text-brand-teal hover:underline"
                    >
                      View Listing
                    </Link>
                    {order.session_id && (
                      <>
                        <span className="text-gray-300">|</span>
                        <Link
                          href={`/dashboard/messages/${order.session_id}`}
                          className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:underline"
                        >
                          <MessageSquare className="w-3.5 h-3.5" />
                          <span>Direct Chat</span>
                        </Link>
                      </>
                    )}
                  </div>

                  <div className="flex items-center gap-2">
                    {!isDelivered ? (
                      <button
                        type="button"
                        disabled={isCompleting}
                        onClick={() => handleCompleteHandover(order.order_id)}
                        className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold shadow-sm transition-colors disabled:opacity-50"
                      >
                        {isCompleting ? (
                          <Loader2 className="w-3.5 h-3.5 animate-spin" />
                        ) : (
                          <CheckCircle2 className="w-3.5 h-3.5" />
                        )}
                        <span>Confirm Handover</span>
                      </button>
                    ) : !hasReviewed ? (
                      <button
                        type="button"
                        onClick={() => openReviewModal(order)}
                        className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold shadow-sm transition-colors"
                      >
                        <Star className="w-3.5 h-3.5" />
                        <span>Leave Review</span>
                      </button>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700">
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        <span>Reviewed</span>
                      </span>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Review Modal */}
      {reviewOrder && (
        <div className="fixed inset-0 z-50 bg-black/60 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-xl shadow-2xl border border-gray-200 w-full max-w-md overflow-hidden">
            <div className="bg-[#131921] text-white px-5 py-4 flex items-center justify-between">
              <h2 className="text-sm font-bold flex items-center gap-2">
                <Star className="w-4 h-4 text-brand-amber" />
                <span>Rate Order {reviewOrder.invoice_number}</span>
              </h2>
              <button
                type="button"
                onClick={() => setReviewOrder(null)}
                className="text-gray-400 hover:text-white"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form onSubmit={handleSubmitReview} className="p-5 space-y-4">
              {reviewError && (
                <div className="p-2.5 rounded bg-rose-50 border border-rose-200 text-xs text-rose-700 font-semibold">
                  {reviewError}
                </div>
              )}
              <div>
                <label className="block text-xs font-bold text-gray-700 uppercase mb-1.5">
                  Star Rating
                </label>
                <div className="flex items-center gap-2">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      onClick={() => setReviewRating(star)}
                      className={`p-2 rounded-lg border transition-colors ${
                        reviewRating >= star
                          ? "bg-amber-50 border-brand-amber text-brand-amber"
                          : "bg-gray-50 border-gray-200 text-gray-300"
                      }`}
                    >
                      <Star
                        className={`w-5 h-5 ${
                          reviewRating >= star ? "fill-brand-amber" : ""
                        }`}
                      />
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <label
                  htmlFor="order-review-feedback"
                  className="block text-xs font-bold text-gray-700 uppercase mb-1.5"
                >
                  Feedback (Optional)
                </label>
                <textarea
                  id="order-review-feedback"
                  rows={3}
                  maxLength={500}
                  value={reviewFeedback}
                  onChange={(e) => setReviewFeedback(e.target.value)}
                  placeholder="Share your campus handover experience..."
                  className="w-full px-3 py-2 text-sm border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-brand-teal"
                />
              </div>
              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setReviewOrder(null)}
                  className="px-4 py-2 rounded-lg text-xs font-semibold text-gray-600 bg-gray-100 hover:bg-gray-200"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={reviewSubmitting}
                  className="px-4 py-2 rounded-lg text-xs font-bold text-white bg-brand-amber hover:bg-brand-amberHover disabled:opacity-50"
                >
                  {reviewSubmitting ? "Submitting..." : "Submit Review"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
