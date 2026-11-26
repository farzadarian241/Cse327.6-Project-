"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
import {
  ShoppingBag,
  ShieldCheck,
  MapPin,
  Truck,
  Banknote,
  Smartphone,
  CreditCard,
  CheckCircle2,
  ArrowRight,
  ArrowLeft,
  AlertCircle,
  Loader2,
  Handshake,
  FileText,
  MessageSquare,
} from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import { useCart } from "@/context/CartContext";
import Badge from "@/components/shared/Badge";

const PAYMENT_METHODS = [
  {
    id: "CASH_ON_HANDOVER",
    label: "Cash on Handover",
    desc: "Inspect the item in person at campus and pay directly in cash.",
    icon: Banknote,
  },
  {
    id: "MOBILE_BANKING",
    label: "Mobile Banking (bKash / Nagad)",
    desc: "Transfer payment digitally via mobile wallet upon handover verification.",
    icon: Smartphone,
  },
  {
    id: "CARD",
    label: "Debit / Credit Card",
    desc: "Settle checkout using Visa, Mastercard, or campus bank card.",
    icon: CreditCard,
  },
];

const DELIVERY_METHODS = [
  {
    id: "CAMPUS_MEETUP",
    label: "Campus Public Meetup",
    desc: "Safe in-person exchange at a university gate, library, or plaza.",
    fee: "Free",
    icon: MapPin,
  },
  {
    id: "LOCAL_COURIER",
    label: "Local Courier Delivery",
    desc: "Dhaka city courier delivery directly to your residential address.",
    fee: "Arrange with Seller",
    icon: Truck,
  },
];

function formatBDT(amount) {
  const num = Number(amount);
  if (!Number.isFinite(num)) return "৳0";
  return `৳${Math.round(num).toLocaleString("en-US")}`;
}

function resolveItemImage(item) {
  if (item?.image_url) return item.image_url;
  const cat = (item?.category || "").toLowerCase();
  if (cat.includes("elect")) return "/uploads/defaults/laptop.jpg";
  if (cat.includes("furn")) return "/uploads/defaults/study-desk.jpg";
  if (cat.includes("cloth")) return "/uploads/defaults/winter-jacket.jpg";
  return "/uploads/defaults/laptop.jpg";
}

export default function CheckoutPage() {
  const { user, loading: authLoading } = useAuth();
  const { items, itemCount, subtotal, loading: cartLoading, refreshCart, clearCart } =
    useCart();

  const [paymentMethod, setPaymentMethod] = useState("CASH_ON_HANDOVER");
  const [deliveryMethod, setDeliveryMethod] = useState("CAMPUS_MEETUP");
  const [shippingAddress, setShippingAddress] = useState("");
  const [addressTouched, setAddressTouched] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const [confirmedOrders, setConfirmedOrders] = useState(null);

  // Sync latest server cart when entering checkout
  useEffect(() => {
    if (user && !confirmedOrders) {
      refreshCart();
    }
  }, [user, confirmedOrders, refreshCart]);

  // Pre-fill shippingAddress from user's campusArea / residentialAddress
  useEffect(() => {
    if (!user || addressTouched) return;
    const campusDefault = user.campus_area || user.campusArea || "";
    const residentialDefault = user.residential_address || user.residentialAddress || "";
    if (deliveryMethod === "CAMPUS_MEETUP") {
      setShippingAddress(campusDefault || residentialDefault || "");
    } else {
      setShippingAddress(residentialDefault || campusDefault || "");
    }
  }, [user, deliveryMethod, addressTouched]);

  const handleDeliveryChange = (methodId) => {
    setDeliveryMethod(methodId);
    if (!addressTouched && user) {
      const campusDefault = user.campus_area || user.campusArea || "";
      const residentialDefault = user.residential_address || user.residentialAddress || "";
      setShippingAddress(
        methodId === "CAMPUS_MEETUP"
          ? campusDefault || residentialDefault || ""
          : residentialDefault || campusDefault || ""
      );
    }
  };

  const handleSubmitOrder = async (e) => {
    e.preventDefault();
    setSubmitError("");

    const trimmedAddress = shippingAddress.trim();
    if (trimmedAddress.length < 4) {
      setSubmitError("Please enter a valid meetup spot or delivery address (at least 4 characters).");
      return;
    }

    if (items.length === 0) {
      setSubmitError("Your cart is empty. Add at least one item before placing an order.");
      return;
    }

    setSubmitting(true);
    try {
      const payload = {
        paymentMethod,
        payment_method: paymentMethod,
        deliveryMethod,
        delivery_method: deliveryMethod,
        shippingAddress: trimmedAddress,
        shipping_address: trimmedAddress,
        listingIds: items.map((item) => item.listing_id),
      };

      const res = await fetch("/api/orders", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify(payload),
      });

      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(
          data.message || data.error || "Unable to complete checkout. Please try again."
        );
      }

      const rawOrders = Array.isArray(data.orders)
        ? data.orders
        : data.order
        ? [data.order]
        : [data];

      const normalizedOrders = rawOrders.map((ord, idx) => ({
        orderId: ord.order_id ?? ord.orderId ?? idx + 1,
        invoiceNumber:
          ord.invoice_number ||
          ord.invoiceNumber ||
          data.invoice_number ||
          data.invoiceNumber ||
          `HB-${new Date().getFullYear()}-${String(ord.order_id ?? ord.orderId ?? 1).padStart(5, "0")}`,
        listingId: ord.listing_id ?? ord.listingId ?? items[idx]?.listing_id ?? null,
        listingTitle:
          ord.listing_title || ord.listingTitle || items[idx]?.title || "Marketplace Item",
        sessionId: ord.session_id ?? ord.sessionId ?? items[idx]?.session_id ?? null,
        finalAgreedPrice:
          ord.final_agreed_price ??
          ord.finalAgreedPrice ??
          items[idx]?.agreed_price ??
          items[idx]?.current_asking_price ??
          0,
        paymentMethod: ord.payment_method || ord.paymentMethod || paymentMethod,
        deliveryMethod: ord.delivery_method || ord.deliveryMethod || deliveryMethod,
        shippingAddress: ord.shipping_address || ord.shippingAddress || trimmedAddress,
      }));

      setConfirmedOrders(normalizedOrders);
      await clearCart();
      await refreshCart();
    } catch (err) {
      setSubmitError(err.message || "Network error during checkout. Please try again.");
    } finally {
      setSubmitting(false);
    }
  };

  if (authLoading) {
    return (
      <div className="min-h-[60vh] flex flex-col items-center justify-center p-4">
        <Loader2 className="w-8 h-8 text-brand-teal animate-spin mb-3" />
        <p className="text-sm font-semibold text-gray-700">Verifying your session...</p>
      </div>
    );
  }

  if (!user) {
    return (
      <div className="min-h-[65vh] max-w-xl mx-auto px-4 py-12 flex items-center justify-center">
        <div className="w-full bg-white border border-gray-200 rounded-2xl p-8 shadow-sm text-center space-y-4">
          <div className="w-14 h-14 rounded-2xl bg-teal-50 border border-teal-200 flex items-center justify-center mx-auto text-brand-teal">
            <ShieldCheck className="w-7 h-7" />
          </div>
          <h1 className="text-2xl font-black text-gray-900">Sign In to Complete Checkout</h1>
          <p className="text-sm text-gray-600 leading-relaxed">
            Checkout locks your campus items, generates an official HaatBodol invoice, and unlocks Direct Chat with the seller for handover.
          </p>
          <div className="flex flex-col sm:flex-row gap-3 justify-center pt-2">
            <Link
              href="/login?redirect=/checkout"
              className="inline-flex items-center justify-center gap-2 px-6 py-3 bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold rounded-lg transition-colors shadow-sm"
            >
              <span>Sign In to Checkout</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              href="/cart"
              className="inline-flex items-center justify-center gap-2 px-5 py-3 bg-gray-100 hover:bg-gray-200 text-gray-800 text-sm font-semibold rounded-lg transition-colors"
            >
              <span>Back to Cart</span>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  // Order Confirmation Screen
  if (confirmedOrders && confirmedOrders.length > 0) {
    const primaryOrder = confirmedOrders[0];
    const totalPaid = confirmedOrders.reduce(
      (sum, o) => sum + (Number(o.finalAgreedPrice) || 0),
      0
    );

    return (
      <div className="max-w-3xl mx-auto py-8 space-y-6">
        <div className="bg-white border border-emerald-200 rounded-2xl overflow-hidden shadow-md">
          <div className="bg-gradient-to-r from-[#131921] via-[#232F3E] to-[#0F766E] text-white p-6 sm:p-8 text-center">
            <div className="w-16 h-16 rounded-full bg-emerald-500/20 border-2 border-emerald-400 flex items-center justify-center mx-auto mb-4">
              <CheckCircle2 className="w-9 h-9 text-emerald-300" />
            </div>
            <h1 className="text-2xl sm:text-3xl font-black tracking-tight">
              Order Confirmed!
            </h1>
            <p className="text-sm text-gray-200 mt-1.5">
              Your items are reserved for handover and your official invoice has been generated.
            </p>
          </div>

          <div className="p-6 sm:p-8 space-y-6">
            {/* Invoice Banner */}
            <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-lg bg-white border border-emerald-200 flex items-center justify-center text-emerald-700">
                  <FileText className="w-5 h-5" />
                </div>
                <div>
                  <span className="text-[11px] font-bold uppercase tracking-wider text-emerald-700 block">
                    {confirmedOrders.length > 1 ? "Primary Invoice Number" : "Invoice Number"}
                  </span>
                  <span className="text-lg font-black text-gray-900 font-mono">
                    {primaryOrder.invoiceNumber}
                  </span>
                </div>
              </div>
              <div className="sm:text-right">
                <span className="text-[11px] font-semibold text-gray-500 block">Order Total</span>
                <span className="text-xl font-black text-brand-teal tabular-nums">
                  {formatBDT(totalPaid)}
                </span>
              </div>
            </div>

            {/* Order Items & Invoices */}
            <div className="space-y-3">
              <h2 className="text-xs font-bold uppercase tracking-wider text-gray-500">
                Confirmed Items ({confirmedOrders.length})
              </h2>
              <div className="divide-y divide-gray-100 border border-gray-200 rounded-xl overflow-hidden">
                {confirmedOrders.map((ord, idx) => (
                  <div
                    key={`${ord.invoiceNumber}-${idx}`}
                    className="p-4 bg-white flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-xs font-mono font-bold text-brand-teal bg-teal-50 px-2 py-0.5 rounded border border-teal-200">
                          {ord.invoiceNumber}
                        </span>
                        <span className="text-sm font-bold text-gray-900">
                          {ord.listingTitle}
                        </span>
                      </div>
                      <p className="text-xs text-gray-500">
                        {ord.deliveryMethod.replaceAll("_", " ")} •{" "}
                        {ord.paymentMethod.replaceAll("_", " ")} • {ord.shippingAddress}
                      </p>
                    </div>
                    <div className="flex items-center gap-3">
                      <span className="text-base font-black text-gray-900 tabular-nums">
                        {formatBDT(ord.finalAgreedPrice)}
                      </span>
                      {ord.sessionId && (
                        <Link
                          href={`/dashboard/messages/${ord.sessionId}`}
                          className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-teal-50 hover:bg-teal-100 text-brand-teal border border-teal-200 text-xs font-bold transition-colors"
                        >
                          <MessageSquare className="w-3.5 h-3.5" />
                          <span>Chat</span>
                        </Link>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>

            {/* Next Step Actions */}
            <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-2">
              <Link
                href="/dashboard?tab=orders"
                className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-6 py-3 rounded-xl bg-brand-teal hover:bg-brand-tealHover text-white text-sm font-bold shadow-sm transition-colors"
              >
                <span>View My Orders in Dashboard</span>
                <ArrowRight className="w-4 h-4" />
              </Link>
              <Link
                href="/listings"
                className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-xl bg-gray-100 hover:bg-gray-200 text-gray-800 text-sm font-semibold transition-colors"
              >
                <span>Continue Browsing</span>
              </Link>
            </div>
          </div>
        </div>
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
            <Link href="/cart" className="hover:underline text-gray-300">
              Cart
            </Link>
            <span className="text-gray-500">/</span>
            <span>Checkout</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black tracking-tight flex items-center gap-2.5">
            <ShoppingBag className="w-7 h-7 text-brand-amber" />
            <span>Secure Campus Checkout</span>
          </h1>
          <p className="text-xs sm:text-sm text-gray-300 mt-1">
            Confirm handover logistics and payment method to lock your order and unlock seller contact details.
          </p>
        </div>

        <Link
          href="/cart"
          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs font-semibold transition-colors self-start sm:self-center"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Back to Cart</span>
        </Link>
      </section>

      {cartLoading && itemCount === 0 ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-12 text-center shadow-sm">
          <Loader2 className="w-8 h-8 text-brand-teal animate-spin mx-auto mb-3" />
          <p className="text-sm font-semibold text-gray-700">Loading checkout items...</p>
        </div>
      ) : itemCount === 0 ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-10 sm:p-14 text-center shadow-sm">
          <ShoppingBag className="w-12 h-12 text-gray-300 mx-auto mb-3" />
          <h2 className="text-xl font-bold text-gray-900 mb-1.5">Nothing in Your Cart to Checkout</h2>
          <p className="text-xs sm:text-sm text-gray-500 max-w-md mx-auto mb-6">
            Add available campus listings to your cart or accept a negotiated offer to proceed to checkout.
          </p>
          <Link
            href="/listings"
            className="inline-flex items-center gap-2 px-6 py-3 rounded-lg bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold shadow-sm transition-colors"
          >
            <span>Browse Listings</span>
            <ArrowRight className="w-4 h-4" />
          </Link>
        </div>
      ) : (
        <form onSubmit={handleSubmitOrder} className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left Column: Delivery, Address, Payment, Items */}
          <div className="lg:col-span-8 space-y-6">
            {submitError && (
              <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-sm flex items-start gap-3">
                <AlertCircle className="w-5 h-5 text-rose-600 flex-shrink-0 mt-0.5" />
                <div>
                  <p className="font-bold">Checkout could not be completed</p>
                  <p className="text-xs text-rose-700 mt-0.5">{submitError}</p>
                </div>
              </div>
            )}

            {/* Step 1: Delivery / Handover Method */}
            <section className="bg-white border border-gray-200 rounded-2xl p-5 sm:p-6 shadow-sm space-y-4">
              <div className="flex items-center gap-2 pb-3 border-b border-gray-100">
                <span className="w-6 h-6 rounded-full bg-[#131921] text-white text-xs font-bold flex items-center justify-center">
                  1
                </span>
                <h2 className="text-base font-bold text-gray-900">Handover & Delivery Method</h2>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {DELIVERY_METHODS.map((method) => {
                  const Icon = method.icon;
                  const selected = deliveryMethod === method.id;
                  return (
                    <button
                      key={method.id}
                      type="button"
                      onClick={() => handleDeliveryChange(method.id)}
                      className={`text-left p-4 rounded-xl border transition-all ${
                        selected
                          ? "border-brand-teal bg-teal-50/70 ring-1 ring-brand-teal"
                          : "border-gray-200 bg-white hover:border-gray-300"
                      }`}
                    >
                      <div className="flex items-center justify-between mb-1.5">
                        <span className="inline-flex items-center gap-2 font-bold text-sm text-gray-900">
                          <Icon className={`w-4 h-4 ${selected ? "text-brand-teal" : "text-gray-500"}`} />
                          <span>{method.label}</span>
                        </span>
                        <span className="text-[11px] font-bold px-2 py-0.5 rounded bg-emerald-100 text-emerald-800">
                          {method.fee}
                        </span>
                      </div>
                      <p className="text-xs text-gray-600 leading-relaxed">{method.desc}</p>
                    </button>
                  );
                })}
              </div>

              <div>
                <label
                  htmlFor="checkout-address"
                  className="block text-xs font-bold text-gray-800 uppercase tracking-wide mb-1.5"
                >
                  {deliveryMethod === "CAMPUS_MEETUP"
                    ? "Preferred Campus Meetup Point / Area"
                    : "Courier Delivery Address"}{" "}
                  <span className="text-rose-500">*</span>
                </label>
                <input
                  id="checkout-address"
                  type="text"
                  value={shippingAddress}
                  onChange={(e) => {
                    setAddressTouched(true);
                    setShippingAddress(e.target.value);
                  }}
                  placeholder={
                    deliveryMethod === "CAMPUS_MEETUP"
                      ? "e.g., North South University Gate 8, Bashundhara R/A"
                      : "e.g., House 12, Road 4, Block C, Bashundhara R/A, Dhaka"
                  }
                  className="w-full px-3.5 py-2.5 rounded-lg border border-gray-300 text-sm text-gray-900 focus:outline-none focus:ring-2 focus:ring-brand-teal"
                  required
                />
                <p className="text-[11px] text-gray-500 mt-1">
                  Pre-filled from your profile. Update if you prefer another Dhaka campus landmark or delivery address.
                </p>
              </div>
            </section>

            {/* Step 2: Payment Method */}
            <section className="bg-white border border-gray-200 rounded-2xl p-5 sm:p-6 shadow-sm space-y-4">
              <div className="flex items-center gap-2 pb-3 border-b border-gray-100">
                <span className="w-6 h-6 rounded-full bg-[#131921] text-white text-xs font-bold flex items-center justify-center">
                  2
                </span>
                <h2 className="text-base font-bold text-gray-900">Payment Method</h2>
              </div>

              <div className="space-y-2.5">
                {PAYMENT_METHODS.map((method) => {
                  const Icon = method.icon;
                  const selected = paymentMethod === method.id;
                  return (
                    <button
                      key={method.id}
                      type="button"
                      onClick={() => setPaymentMethod(method.id)}
                      className={`w-full text-left p-4 rounded-xl border flex items-start gap-3 transition-all ${
                        selected
                          ? "border-brand-amber bg-amber-50/70 ring-1 ring-brand-amber"
                          : "border-gray-200 bg-white hover:border-gray-300"
                      }`}
                    >
                      <div
                        className={`w-9 h-9 rounded-lg flex items-center justify-center flex-shrink-0 ${
                          selected
                            ? "bg-brand-amber text-white"
                            : "bg-gray-100 text-gray-600"
                        }`}
                      >
                        <Icon className="w-4 h-4" />
                      </div>
                      <div className="flex-1">
                        <div className="flex items-center justify-between">
                          <span className="font-bold text-sm text-gray-900">{method.label}</span>
                          {selected && <CheckCircle2 className="w-4 h-4 text-brand-amber" />}
                        </div>
                        <p className="text-xs text-gray-600 mt-0.5">{method.desc}</p>
                      </div>
                    </button>
                  );
                })}
              </div>
            </section>

            {/* Step 3: Review Items */}
            <section className="bg-white border border-gray-200 rounded-2xl overflow-hidden shadow-sm">
              <div className="px-5 py-3.5 bg-gray-50 border-b border-gray-200 flex items-center gap-2">
                <span className="w-6 h-6 rounded-full bg-[#131921] text-white text-xs font-bold flex items-center justify-center">
                  3
                </span>
                <h2 className="text-sm font-bold text-gray-900">
                  Review Items ({itemCount})
                </h2>
              </div>

              <ul className="divide-y divide-gray-100">
                {items.map((item) => {
                  const hasAgreedOffer =
                    item.agreed_price !== null && item.agreed_price !== undefined;
                  const price = hasAgreedOffer
                    ? Number(item.agreed_price)
                    : Number(item.current_asking_price || item.price || 0);
                  return (
                    <li key={item.listing_id} className="p-4 flex items-center gap-4">
                      <img
                        src={resolveItemImage(item)}
                        alt={item.title}
                        className="w-16 h-16 rounded-lg border border-gray-200 bg-gray-50 object-contain p-1 flex-shrink-0"
                      />
                      <div className="flex-1 min-w-0">
                        <div className="flex flex-wrap items-center gap-1.5 mb-0.5">
                          <Badge variant="condition" size="xs">
                            {item.item_condition || item.condition || "Good"}
                          </Badge>
                          {hasAgreedOffer && (
                            <span className="inline-flex items-center gap-1 text-[10px] font-bold text-emerald-700 bg-emerald-50 border border-emerald-200 px-1.5 py-0.5 rounded-full">
                              <Handshake className="w-3 h-3" />
                              Agreed Offer
                            </span>
                          )}
                        </div>
                        <p className="text-sm font-bold text-gray-900 truncate">{item.title}</p>
                        {item.pickup_location && (
                          <p className="text-xs text-gray-500 truncate">{item.pickup_location}</p>
                        )}
                      </div>
                      <div className="text-right flex-shrink-0">
                        <span className="text-sm font-black text-gray-900 tabular-nums">
                          {formatBDT(price)}
                        </span>
                      </div>
                    </li>
                  );
                })}
              </ul>
            </section>
          </div>

          {/* Right Column: Place Order Summary */}
          <aside className="lg:col-span-4">
            <div className="bg-white border border-gray-200 rounded-2xl overflow-hidden shadow-sm sticky top-28">
              <div className="bg-[#131921] text-white px-5 py-3.5">
                <h2 className="text-sm font-bold">Checkout Summary</h2>
              </div>

              <div className="p-5 space-y-4">
                <div className="space-y-2 text-sm">
                  <div className="flex items-center justify-between text-gray-600">
                    <span>Items ({itemCount})</span>
                    <span className="font-bold text-gray-900 tabular-nums">
                      {formatBDT(subtotal)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between text-gray-600 text-xs">
                    <span>Platform Fee</span>
                    <span className="font-semibold text-emerald-700">Free</span>
                  </div>
                  <div className="pt-3 border-t border-gray-200 flex items-center justify-between">
                    <span className="text-base font-bold text-gray-900">Order Total</span>
                    <span className="text-xl font-black text-brand-teal tabular-nums">
                      {formatBDT(subtotal)}
                    </span>
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={submitting}
                  className="w-full py-3.5 px-4 rounded-xl bg-brand-amber hover:bg-brand-amberHover text-white text-sm font-bold flex items-center justify-center gap-2 shadow-sm transition-colors disabled:opacity-60 disabled:cursor-not-allowed"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="w-4 h-4 animate-spin" />
                      <span>Confirming Order...</span>
                    </>
                  ) : (
                    <>
                      <CheckCircle2 className="w-4 h-4" />
                      <span>Place Order ({formatBDT(subtotal)})</span>
                    </>
                  )}
                </button>

                <div className="pt-2 border-t border-gray-100 flex items-start gap-2 text-[11px] text-gray-500">
                  <ShieldCheck className="w-4 h-4 text-brand-teal flex-shrink-0 mt-0.5" />
                  <span>
                    Placing this order locks the item(s) for you and unlocks Direct Chat with the seller for safe campus handover.
                  </span>
                </div>
              </div>
            </div>
          </aside>
        </form>
      )}
    </div>
  );
}
