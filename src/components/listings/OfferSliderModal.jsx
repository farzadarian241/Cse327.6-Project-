"use client";

import React, { useState, useEffect, useMemo } from "react";
import {
  X,
  Sliders,
  AlertCircle,
  CheckCircle2,
  Loader2,
  TrendingDown,
  ShieldCheck,
  Handshake,
} from "lucide-react";

function formatBDT(value) {
  const num = Number(value);
  if (!Number.isFinite(num)) return "৳0";
  return `৳${Math.round(num).toLocaleString("en-US")}`;
}

/**
 * Interactive Offer & Counter-Offer Modal.
 * - mode="initial": Round 1 buyer offer strictly constrained to [ceil(asking*0.70), floor(asking*0.85)].
 * - mode="counter": Rounds 2-3 counter-offer within valid negotiation bounds; blocks countering when round >= 3.
 */
export default function OfferSliderModal({
  isOpen,
  onClose,
  mode = "initial",
  listing = null,
  session = null,
  isSeller = false,
  onSuccess = null,
}) {
  const isCounterMode = mode === "counter";

  const listingId =
    session?.listing_id ?? session?.listingId ?? listing?.listing_id ?? listing?.listingId;
  const listingTitle =
    session?.listing_title ??
    session?.listingTitle ??
    listing?.title ??
    `Listing #${listingId || ""}`;
  const askingPrice = Number(
    session?.asking_price ??
      session?.askingPrice ??
      session?.current_asking_price ??
      listing?.current_asking_price ??
      listing?.currentAskingPrice ??
      0
  );

  const sessionId = session?.session_id ?? session?.sessionId ?? null;
  const currentRound = Number(session?.round_count ?? session?.roundCount ?? 1);
  const currentOffer = Number(
    session?.current_offer_amount ?? session?.currentOfferAmount ?? session?.offer_amount ?? 0
  );

  // Compute strict slider bounds
  const { minBound, maxBound, isRoundBlocked } = useMemo(() => {
    if (!isCounterMode) {
      const low = Math.ceil(askingPrice * 0.7);
      const high = Math.max(low, Math.floor(askingPrice * 0.85));
      return { minBound: low, maxBound: high, isRoundBlocked: false };
    }

    const blocked = currentRound >= 3;
    const sliderFloor = Number(
      session?.min_slider_price ?? session?.minSliderPrice ?? Math.ceil(askingPrice * 0.7)
    );
    const sliderCap = Number(
      session?.max_slider_price ?? session?.maxSliderPrice ?? Math.floor(askingPrice * 0.85)
    );

    if (isSeller) {
      const low = Math.max(1, Math.round(Math.min(currentOffer || sliderFloor, askingPrice || sliderCap)));
      const high = Math.max(low, Math.round(askingPrice || sliderCap || currentOffer));
      return { minBound: low, maxBound: high, isRoundBlocked: blocked };
    }

    // Buyer Round 3 final counter: between 70% floor and seller's current counter (or asking price)
    const low = Math.max(1, Math.round(sliderFloor || Math.ceil(askingPrice * 0.7)));
    const highCandidate = currentOffer > low ? currentOffer : askingPrice || sliderCap;
    const high = Math.max(low, Math.round(highCandidate));
    return { minBound: low, maxBound: high, isRoundBlocked: blocked };
  }, [isCounterMode, askingPrice, currentRound, currentOffer, session, isSeller]);

  const defaultAmount = useMemo(() => {
    if (minBound >= maxBound) return minBound;
    if (!isCounterMode) {
      return Math.round((minBound + maxBound) / 2);
    }
    return Math.round((minBound + maxBound) / 2);
  }, [minBound, maxBound, isCounterMode]);

  const [offerAmount, setOfferAmount] = useState(defaultAmount);
  const [inputValue, setInputValue] = useState(String(defaultAmount));
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (isOpen) {
      setOfferAmount(defaultAmount);
      setInputValue(String(defaultAmount));
      setError("");
      setSubmitting(false);
    }
  }, [isOpen, defaultAmount, sessionId, listingId, mode]);

  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e) => {
      if (e.key === "Escape" && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [isOpen, submitting, onClose]);

  if (!isOpen) return null;

  const numericOffer = Number(offerAmount);
  const discountPercent =
    askingPrice > 0 && Number.isFinite(numericOffer)
      ? Math.max(0, Math.round(((askingPrice - numericOffer) / askingPrice) * 100))
      : 0;
  const percentOfAsking =
    askingPrice > 0 && Number.isFinite(numericOffer)
      ? Math.round((numericOffer / askingPrice) * 100)
      : 0;

  const handleSliderChange = (e) => {
    const val = Number(e.target.value);
    setOfferAmount(val);
    setInputValue(String(val));
    setError("");
  };

  const handleInputChange = (e) => {
    const raw = e.target.value;
    setInputValue(raw);
    setError("");
    const parsed = Number(raw);
    if (raw !== "" && Number.isFinite(parsed)) {
      const clamped = Math.min(maxBound, Math.max(minBound, Math.round(parsed)));
      setOfferAmount(clamped);
    }
  };

  const handleInputBlur = () => {
    const parsed = Number(inputValue);
    if (!Number.isFinite(parsed) || inputValue.trim() === "") {
      setOfferAmount(minBound);
      setInputValue(String(minBound));
      return;
    }
    const clamped = Math.min(maxBound, Math.max(minBound, Math.round(parsed)));
    setOfferAmount(clamped);
    setInputValue(String(clamped));
  };

  const applyPreset = (ratio) => {
    const target = Math.min(maxBound, Math.max(minBound, Math.round(askingPrice * ratio)));
    setOfferAmount(target);
    setInputValue(String(target));
    setError("");
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (isRoundBlocked) {
      setError("Maximum 3 negotiation rounds reached. Only Accept or Reject is allowed.");
      return;
    }

    const parsed = Math.round(Number(inputValue));
    if (!Number.isFinite(parsed) || parsed < minBound || parsed > maxBound) {
      setError(
        `Offer amount must be between ${formatBDT(minBound)} and ${formatBDT(maxBound)}.`
      );
      return;
    }

    setSubmitting(true);
    setError("");

    try {
      const endpoint = isCounterMode
        ? `/api/offers/${encodeURIComponent(sessionId)}/counter`
        : "/api/offers";
      const payload = isCounterMode
        ? { offerAmount: parsed }
        : { listingId: Number(listingId), offerAmount: parsed };

      const res = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        throw new Error(
          data.message || data.error || `Request failed (HTTP ${res.status}).`
        );
      }

      onSuccess?.(data, parsed);
      onClose?.();
    } catch (err) {
      setError(err.message || "Could not submit your offer. Please try again.");
    } finally {
      setSubmitting(false);
    }
  };

  const sliderProgress =
    maxBound > minBound
      ? Math.min(100, Math.max(0, ((numericOffer - minBound) / (maxBound - minBound)) * 100))
      : 100;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="offer-slider-modal-title"
      onClick={(e) => {
        if (e.target === e.currentTarget && !submitting) onClose?.();
      }}
    >
      <div className="bg-white rounded-2xl shadow-2xl border border-gray-200 w-full max-w-lg overflow-hidden">
        {/* Header */}
        <div className="bg-[#131921] text-white px-5 py-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="p-2 rounded-lg bg-[#232F3E] border border-[#37475A] text-brand-amber shrink-0">
              {isCounterMode ? (
                <Handshake className="w-4 h-4" />
              ) : (
                <Sliders className="w-4 h-4" />
              )}
            </div>
            <div className="min-w-0">
              <h2 id="offer-slider-modal-title" className="text-sm font-bold truncate">
                {isCounterMode ? "Submit Counter-Offer" : "Make an Offer (70%–85%)"}
              </h2>
              <p className="text-[11px] text-gray-300 truncate">{listingTitle}</p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => !submitting && onClose?.()}
            disabled={submitting}
            className="p-1.5 rounded-lg hover:bg-white/10 text-gray-300 hover:text-white transition-colors"
            aria-label="Close offer modal"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body */}
        <form onSubmit={handleSubmit} className="p-5 sm:p-6 space-y-5">
          {/* Round & Pricing Context Strip */}
          <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
            <div className="bg-gray-50 border border-gray-200 rounded-xl p-3">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-gray-500">
                Asking Price
              </span>
              <span className="text-sm font-black text-gray-900 tabular-nums">
                {formatBDT(askingPrice)}
              </span>
            </div>

            {isCounterMode ? (
              <div className="bg-amber-50 border border-amber-200 rounded-xl p-3">
                <span className="block text-[10px] font-bold uppercase tracking-wider text-amber-800">
                  Current Offer
                </span>
                <span className="text-sm font-black text-brand-amber tabular-nums">
                  {formatBDT(currentOffer)}
                </span>
              </div>
            ) : (
              <div className="bg-teal-50 border border-teal-200 rounded-xl p-3">
                <span className="block text-[10px] font-bold uppercase tracking-wider text-brand-teal">
                  Allowed Range
                </span>
                <span className="text-xs font-extrabold text-brand-teal tabular-nums">
                  {formatBDT(minBound)} – {formatBDT(maxBound)}
                </span>
              </div>
            )}

            <div className="bg-[#232F3E] text-white rounded-xl p-3 col-span-2 sm:col-span-1">
              <span className="block text-[10px] font-bold uppercase tracking-wider text-gray-300">
                Negotiation Round
              </span>
              <span className="text-sm font-black text-amber-300 tabular-nums">
                {isCounterMode ? `Round ${currentRound} of 3` : "Round 1 of 3"}
              </span>
            </div>
          </div>

          {isRoundBlocked ? (
            <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 space-y-2">
              <div className="flex items-center gap-2 font-bold text-sm">
                <AlertCircle className="w-4 h-4 text-rose-600 shrink-0" />
                <span>Round 3 Limit Reached</span>
              </div>
              <p className="text-xs leading-relaxed">
                HaatBodol limits negotiations to 3 rounds maximum. No further counter-offers can be
                submitted on this session — please Accept or Reject the current offer of{" "}
                <strong>{formatBDT(currentOffer)}</strong>.
              </p>
            </div>
          ) : (
            <>
              {/* Live Offer Readout Card */}
              <div className="bg-gradient-to-br from-slate-50 to-teal-50/40 border border-gray-200 rounded-2xl p-4 space-y-3">
                <div className="flex items-center justify-between gap-2 flex-wrap">
                  <span className="text-xs font-bold uppercase tracking-wider text-gray-600">
                    {isCounterMode
                      ? `Your Round ${currentRound + 1} Counter-Offer`
                      : "Your Initial Offer"}
                  </span>
                  <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-bold bg-emerald-100 text-emerald-800 border border-emerald-200 tabular-nums">
                    <TrendingDown className="w-3.5 h-3.5" />
                    <span>
                      {discountPercent}% off asking ({percentOfAsking}% of price)
                    </span>
                  </span>
                </div>

                <div className="flex items-center justify-between gap-4">
                  <div className="text-3xl font-black text-gray-900 tabular-nums">
                    {formatBDT(numericOffer)}
                  </div>

                  <div className="flex items-center gap-1.5">
                    <label
                      htmlFor="offer-numeric-input"
                      className="text-xs font-semibold text-gray-600"
                    >
                      ৳
                    </label>
                    <input
                      id="offer-numeric-input"
                      type="number"
                      min={minBound}
                      max={maxBound}
                      step={1}
                      value={inputValue}
                      onChange={handleInputChange}
                      onBlur={handleInputBlur}
                      className="w-28 px-2.5 py-1.5 text-sm font-bold text-gray-900 bg-white border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-brand-teal tabular-nums text-right"
                    />
                  </div>
                </div>

                {/* Range Slider */}
                <div className="space-y-1.5 pt-1">
                  <input
                    type="range"
                    aria-label="Offer amount slider"
                    min={minBound}
                    max={maxBound}
                    step={1}
                    value={numericOffer}
                    onChange={handleSliderChange}
                    className="w-full h-2.5 rounded-lg appearance-none cursor-pointer accent-[#0F766E] bg-gray-200"
                    style={{
                      background: `linear-gradient(to right, #0F766E 0%, #D97706 ${sliderProgress}%, #E5E7EB ${sliderProgress}%, #E5E7EB 100%)`,
                    }}
                  />
                  <div className="flex items-center justify-between text-[11px] font-semibold text-gray-500 tabular-nums">
                    <span>
                      Min: {formatBDT(minBound)}
                      {!isCounterMode && " (70%)"}
                    </span>
                    <span>
                      Max: {formatBDT(maxBound)}
                      {!isCounterMode && " (85%)"}
                    </span>
                  </div>
                </div>

                {/* Quick Presets for Initial Mode */}
                {!isCounterMode && (
                  <div className="flex items-center gap-2 pt-1 flex-wrap">
                    <span className="text-[11px] font-semibold text-gray-500">Quick select:</span>
                    {[
                      { label: "70% Floor", ratio: 0.7 },
                      { label: "78% Balanced", ratio: 0.78 },
                      { label: "85% Strong", ratio: 0.85 },
                    ].map((preset) => (
                      <button
                        key={preset.label}
                        type="button"
                        onClick={() => applyPreset(preset.ratio)}
                        className="px-2.5 py-1 rounded-md text-[11px] font-bold bg-white hover:bg-teal-50 text-gray-700 hover:text-brand-teal border border-gray-300 hover:border-brand-teal transition-colors"
                      >
                        {preset.label}
                      </button>
                    ))}
                  </div>
                )}
              </div>

              {/* Anti-Lowball & Deal Lock Policy Note */}
              <div className="flex items-start gap-2.5 p-3 rounded-xl bg-gray-50 border border-gray-200 text-xs text-gray-600">
                <ShieldCheck className="w-4 h-4 text-brand-teal shrink-0 mt-0.5" />
                <p className="leading-relaxed">
                  {isCounterMode
                    ? "Submitting a counter-offer advances the negotiation round. Once either party accepts, the listing locks as RESERVED and Direct Chat unlocks."
                    : "Anti-lowball protection restricts initial offers between 70% and 85% of the asking price. If accepted, seller phone and address unmask in Direct Chat."}
                </p>
              </div>
            </>
          )}

          {error && (
            <div
              role="alert"
              className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-xs font-medium text-rose-700 flex items-start gap-2"
            >
              <AlertCircle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          {/* Footer Buttons */}
          <div className="flex items-center justify-end gap-2.5 pt-2 border-t border-gray-100">
            <button
              type="button"
              onClick={() => onClose?.()}
              disabled={submitting}
              className="px-4 py-2.5 rounded-xl bg-gray-100 hover:bg-gray-200 text-gray-700 text-xs font-semibold transition-colors"
            >
              Cancel
            </button>
            {!isRoundBlocked && (
              <button
                type="submit"
                disabled={submitting}
                className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-brand-amber hover:bg-brand-amberHover text-white text-xs font-bold shadow-sm transition-colors disabled:opacity-60"
              >
                {submitting ? (
                  <>
                    <Loader2 className="w-4 h-4 animate-spin" />
                    <span>Submitting...</span>
                  </>
                ) : (
                  <>
                    <CheckCircle2 className="w-4 h-4" />
                    <span>
                      {isCounterMode
                        ? `Send Counter (${formatBDT(numericOffer)})`
                        : `Submit Offer (${formatBDT(numericOffer)})`}
                    </span>
                  </>
                )}
              </button>
            )}
          </div>
        </form>
      </div>
    </div>
  );
}
