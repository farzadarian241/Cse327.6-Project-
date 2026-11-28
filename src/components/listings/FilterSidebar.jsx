"use client";

import React, { useState, useEffect } from "react";
import {
  SlidersHorizontal,
  X,
  RotateCcw,
  Clock,
  ShieldCheck,
  MapPin,
  Tag,
  Banknote,
  Sparkles,
  Check,
  ChevronDown,
  ChevronUp,
  ChevronRight,
  FolderTree,
} from "lucide-react";

const FALLBACK_CATEGORY_TREE = {
  node_type: "ROOT",
  name: "All Categories",
  listing_count: null,
  children: [
    {
      node_type: "COMPOSITE",
      name: "Electronic Devices",
      children: [
        {
          node_type: "COMPOSITE",
          name: "Laptops",
          children: [
            { node_type: "LEAF", name: "MacBooks", children: [] },
            { node_type: "LEAF", name: "Windows & Ultrabooks", children: [] },
          ],
        },
        {
          node_type: "COMPOSITE",
          name: "Mobile & Tablets",
          children: [
            { node_type: "LEAF", name: "Smartphones", children: [] },
            { node_type: "LEAF", name: "Tablets & E-Readers", children: [] },
          ],
        },
        {
          node_type: "COMPOSITE",
          name: "Monitors & Peripherals",
          children: [
            { node_type: "LEAF", name: "Monitors & Displays", children: [] },
            { node_type: "LEAF", name: "Headphones & Audio", children: [] },
            { node_type: "LEAF", name: "Mice & Keyboards", children: [] },
          ],
        },
      ],
    },
    {
      node_type: "COMPOSITE",
      name: "Furniture",
      children: [
        {
          node_type: "COMPOSITE",
          name: "Desks & Tables",
          children: [
            { node_type: "LEAF", name: "Study Desks", children: [] },
            { node_type: "LEAF", name: "Laptop & Bedside Tables", children: [] },
          ],
        },
        {
          node_type: "COMPOSITE",
          name: "Seating & Storage",
          children: [
            { node_type: "LEAF", name: "Ergonomic Chairs", children: [] },
            { node_type: "LEAF", name: "Bookshelves & Storage", children: [] },
          ],
        },
      ],
    },
    {
      node_type: "COMPOSITE",
      name: "Clothing",
      children: [
        {
          node_type: "COMPOSITE",
          name: "Outerwear & Hoodies",
          children: [
            { node_type: "LEAF", name: "Winter Jackets", children: [] },
            { node_type: "LEAF", name: "Hoodies & Sweatshirts", children: [] },
          ],
        },
        {
          node_type: "COMPOSITE",
          name: "Footwear & Everyday Wear",
          children: [
            { node_type: "LEAF", name: "Sneakers & Footwear", children: [] },
            { node_type: "LEAF", name: "Traditional & Formal", children: [] },
            { node_type: "LEAF", name: "Casual & Denim", children: [] },
          ],
        },
      ],
    },
  ],
};

const FALLBACK_LOCATION_TREE = {
  node_type: "ROOT",
  name: "All Campus Areas",
  children: [
    {
      node_type: "COMPOSITE",
      name: "Bashundhara Zone",
      children: [
        { node_type: "LEAF", name: "Bashundhara", children: [] },
        { node_type: "LEAF", name: "NSU", children: [] },
      ],
    },
    {
      node_type: "COMPOSITE",
      name: "Mohakhali & Badda",
      children: [
        { node_type: "LEAF", name: "Mohakhali", children: [] },
        { node_type: "LEAF", name: "BRACU", children: [] },
      ],
    },
    {
      node_type: "COMPOSITE",
      name: "Dhanmondi Zone",
      children: [{ node_type: "LEAF", name: "Dhanmondi", children: [] }],
    },
    {
      node_type: "COMPOSITE",
      name: "DU & Shahbagh",
      children: [
        { node_type: "LEAF", name: "Dhaka University", children: [] },
        { node_type: "LEAF", name: "Nilkhet", children: [] },
      ],
    },
    {
      node_type: "COMPOSITE",
      name: "Uttara & Mirpur",
      children: [
        { node_type: "LEAF", name: "Uttara", children: [] },
        { node_type: "LEAF", name: "Mirpur", children: [] },
      ],
    },
  ],
};

const CONDITIONS = [
  { value: "Like New", label: "Like New", dotClass: "bg-emerald-500" },
  { value: "Good", label: "Good", dotClass: "bg-sky-500" },
  { value: "Fair", label: "Fair", dotClass: "bg-amber-500" },
  { value: "Needs Repair", label: "Needs Repair", dotClass: "bg-orange-500" },
];

function nodeContainsName(node, targetName) {
  if (!node || !targetName) return false;
  if (String(node.name).toLowerCase() === String(targetName).toLowerCase()) return true;
  if (!Array.isArray(node.children)) return false;
  return node.children.some((child) => nodeContainsName(child, targetName));
}

/**
 * Faceted Filter Sidebar for the HaatBodol Marketplace Browse page.
 * Renders the Hierarchical Category & Campus Area Composite trees with live recursive listing counts.
 */
export default function FilterSidebar({
  filters = {},
  onFilterChange,
  onResetFilters,
  activeFilterCount = 0,
  totalResults = null,
  categoryTree = null,
  locationTree = null,
}) {
  const [mobileOpen, setMobileOpen] = useState(false);

  const activeCategoryTree = categoryTree || FALLBACK_CATEGORY_TREE;
  const activeLocationTree = locationTree || FALLBACK_LOCATION_TREE;

  const [expandedCategories, setExpandedCategories] = useState({
    "Electronic Devices": true,
    Furniture: true,
    Clothing: true,
  });

  const [minPriceInput, setMinPriceInput] = useState(filters.minPrice || "");
  const [maxPriceInput, setMaxPriceInput] = useState(filters.maxPrice || "");
  const [locationInput, setLocationInput] = useState(filters.location || "");
  const [priceError, setPriceError] = useState("");

  // Auto-expand ancestor branches when a deep subcategory filter is active in URL
  useEffect(() => {
    if (!filters.category) return;
    const expandMatching = (node, acc) => {
      if (!node || !Array.isArray(node.children) || node.children.length === 0) return false;
      const childMatch = node.children.some(
        (c) =>
          String(c.name).toLowerCase() === filters.category.toLowerCase() ||
          expandMatching(c, acc)
      );
      if (childMatch && node.name) {
        acc[node.name] = true;
      }
      return childMatch;
    };
    const updates = {};
    expandMatching(activeCategoryTree, updates);
    if (Object.keys(updates).length > 0) {
      setExpandedCategories((prev) => ({ ...prev, ...updates }));
    }
  }, [filters.category, activeCategoryTree]);

  useEffect(() => {
    setMinPriceInput(filters.minPrice || "");
    setMaxPriceInput(filters.maxPrice || "");
    setPriceError("");
  }, [filters.minPrice, filters.maxPrice]);

  useEffect(() => {
    setLocationInput(filters.location || "");
  }, [filters.location]);

  useEffect(() => {
    if (!mobileOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = prevOverflow;
    };
  }, [mobileOpen]);

  const toggleExpandCategory = (name) => {
    setExpandedCategories((prev) => ({ ...prev, [name]: !prev[name] }));
  };

  const handleApplyPrice = (e) => {
    if (e) e.preventDefault();
    const minStr = String(minPriceInput).trim();
    const maxStr = String(maxPriceInput).trim();

    if (minStr && (isNaN(Number(minStr)) || Number(minStr) < 0)) {
      setPriceError("Minimum price must be 0 or higher.");
      return;
    }
    if (maxStr && (isNaN(Number(maxStr)) || Number(maxStr) < 0)) {
      setPriceError("Maximum price must be 0 or higher.");
      return;
    }
    if (minStr && maxStr && Number(minStr) > Number(maxStr)) {
      setPriceError("Minimum price cannot exceed maximum price.");
      return;
    }

    setPriceError("");
    onFilterChange({ minPrice: minStr, maxPrice: maxStr });
  };

  const handleApplyLocation = (e) => {
    if (e) e.preventDefault();
    onFilterChange({ location: locationInput.trim() });
  };

  const handleCampusClick = (area) => {
    const isSelected = (filters.location || "").toLowerCase() === area.toLowerCase();
    const nextLocation = isSelected ? "" : area;
    setLocationInput(nextLocation);
    onFilterChange({ location: nextLocation });
  };

  const handleConditionClick = (conditionValue) => {
    const nextCondition = filters.condition === conditionValue ? "" : conditionValue;
    onFilterChange({ condition: nextCondition });
  };

  const handleReset = () => {
    setMinPriceInput("");
    setMaxPriceInput("");
    setLocationInput("");
    setPriceError("");
    if (onResetFilters) {
      onResetFilters();
    }
  };

  const renderCategoryNode = (node, depth = 0) => {
    const hasChildren = Array.isArray(node.children) && node.children.length > 0;
    const isExpanded = Boolean(expandedCategories[node.name]);
    const isActive =
      (filters.category || "").toLowerCase() === String(node.name).toLowerCase();
    const hasActiveDescendant =
      !isActive && filters.category && nodeContainsName(node, filters.category);

    return (
      <div key={node.name} className="space-y-0.5">
        <div
          className={`flex items-center gap-1 rounded-lg transition-colors ${
            isActive
              ? "bg-teal-50 text-brand-teal font-bold border border-teal-200"
              : hasActiveDescendant
              ? "bg-teal-50/40 text-teal-900 font-semibold border border-transparent"
              : "text-gray-700 hover:bg-gray-50 border border-transparent"
          }`}
          style={{ paddingLeft: `${depth * 10 + 4}px` }}
        >
          {hasChildren ? (
            <button
              type="button"
              onClick={() => toggleExpandCategory(node.name)}
              className="p-1 text-gray-400 hover:text-gray-700 flex-shrink-0"
              aria-label={`Toggle ${node.name} subcategories`}
            >
              {isExpanded ? (
                <ChevronDown className="w-3.5 h-3.5" />
              ) : (
                <ChevronRight className="w-3.5 h-3.5" />
              )}
            </button>
          ) : (
            <span className="w-5 flex-shrink-0 text-center text-[10px] text-gray-300">•</span>
          )}

          <button
            type="button"
            onClick={() =>
              onFilterChange({ category: isActive ? "" : node.name })
            }
            className="flex-1 flex items-center justify-between py-1.5 pr-2 text-xs text-left min-w-0"
          >
            <span className="truncate">{node.name}</span>
            <span className="flex items-center gap-1 flex-shrink-0 ml-1">
              {typeof node.listing_count === "number" && (
                <span
                  className={`text-[10px] px-1.5 py-0.2 rounded-full tabular-nums ${
                    isActive
                      ? "bg-brand-teal text-white font-bold"
                      : "bg-gray-100 text-gray-500 font-medium"
                  }`}
                >
                  {node.listing_count}
                </span>
              )}
              {isActive && <Check className="w-3 h-3 text-brand-teal" />}
            </span>
          </button>
        </div>

        {hasChildren && isExpanded && (
          <div className="space-y-0.5">
            {node.children.map((child) => renderCategoryNode(child, depth + 1))}
          </div>
        )}
      </div>
    );
  };

  const renderFilterSections = () => (
    <div className="divide-y divide-gray-100">
      {/* 1. Hierarchical Category Composite Tree */}
      <div className="p-4">
        <div className="flex items-center justify-between mb-2.5">
          <div className="flex items-center gap-1.5">
            <FolderTree className="w-3.5 h-3.5 text-brand-teal" />
            <h3 className="text-xs font-bold uppercase tracking-wider text-gray-800">
              Categories
            </h3>
          </div>
          {filters.category && (
            <button
              type="button"
              onClick={() => onFilterChange({ category: "" })}
              className="text-[11px] font-medium text-brand-teal hover:underline"
            >
              All
            </button>
          )}
        </div>

        <div className="space-y-1">
          <button
            type="button"
            onClick={() => onFilterChange({ category: "" })}
            className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-lg text-xs font-medium transition-colors text-left ${
              !(filters.category || "")
                ? "bg-teal-50 text-brand-teal font-bold border border-teal-200"
                : "text-gray-700 hover:bg-gray-50 border border-transparent"
            }`}
          >
            <span className="flex items-center gap-1.5">
              <Tag className="w-3 h-3" />
              <span>All Categories</span>
            </span>
            {typeof activeCategoryTree?.listing_count === "number" && (
              <span className="text-[10px] px-1.5 py-0.2 rounded-full bg-gray-100 text-gray-600 tabular-nums">
                {activeCategoryTree.listing_count}
              </span>
            )}
          </button>

          {(activeCategoryTree?.children || []).map((branch) =>
            renderCategoryNode(branch, 0)
          )}
        </div>
      </div>

      {/* 2. Price Range (BDT ৳) */}
      <div className="p-4">
        <div className="flex items-center gap-1.5 mb-2.5">
          <Banknote className="w-3.5 h-3.5 text-brand-teal" />
          <h3 className="text-xs font-bold uppercase tracking-wider text-gray-800">
            Price Range (BDT ৳)
          </h3>
        </div>
        <form onSubmit={handleApplyPrice} className="space-y-2.5">
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label
                htmlFor="filter-min-price"
                className="block text-[11px] font-medium text-gray-500 mb-1"
              >
                Min (৳)
              </label>
              <input
                id="filter-min-price"
                type="number"
                min="0"
                step="100"
                placeholder="0"
                value={minPriceInput}
                onChange={(e) => {
                  setMinPriceInput(e.target.value);
                  if (priceError) setPriceError("");
                }}
                className="w-full px-2.5 py-1.5 text-xs bg-white border border-gray-300 rounded-md focus:outline-none focus:ring-2 focus:ring-brand-teal focus:border-brand-teal tabular-nums"
              />
            </div>
            <div>
              <label
                htmlFor="filter-max-price"
                className="block text-[11px] font-medium text-gray-500 mb-1"
              >
                Max (৳)
              </label>
              <input
                id="filter-max-price"
                type="number"
                min="0"
                step="100"
                placeholder="Any"
                value={maxPriceInput}
                onChange={(e) => {
                  setMaxPriceInput(e.target.value);
                  if (priceError) setPriceError("");
                }}
                className="w-full px-2.5 py-1.5 text-xs bg-white border border-gray-300 rounded-md focus:outline-none focus:ring-2 focus:ring-brand-teal focus:border-brand-teal tabular-nums"
              />
            </div>
          </div>

          {priceError && (
            <p className="text-[11px] text-rose-600 font-medium">{priceError}</p>
          )}

          <div className="flex items-center gap-1.5">
            <button
              type="submit"
              className="flex-1 py-1.5 px-3 bg-[#232F3E] hover:bg-[#131921] text-white text-xs font-semibold rounded-md transition-colors"
            >
              Apply Price
            </button>
            {(filters.minPrice || filters.maxPrice) && (
              <button
                type="button"
                onClick={() => {
                  setMinPriceInput("");
                  setMaxPriceInput("");
                  setPriceError("");
                  onFilterChange({ minPrice: "", maxPrice: "" });
                }}
                className="py-1.5 px-2.5 text-xs text-gray-600 hover:text-gray-900 bg-gray-100 hover:bg-gray-200 rounded-md transition-colors"
                title="Clear price range"
              >
                Clear
              </button>
            )}
          </div>
        </form>
      </div>

      {/* 3. Item Condition */}
      <div className="p-4">
        <div className="flex items-center justify-between mb-2.5">
          <div className="flex items-center gap-1.5">
            <Sparkles className="w-3.5 h-3.5 text-brand-teal" />
            <h3 className="text-xs font-bold uppercase tracking-wider text-gray-800">
              Condition
            </h3>
          </div>
          {filters.condition && (
            <button
              type="button"
              onClick={() => onFilterChange({ condition: "" })}
              className="text-[11px] font-medium text-brand-teal hover:underline"
            >
              Any
            </button>
          )}
        </div>
        <div className="grid grid-cols-2 gap-1.5">
          {CONDITIONS.map((cond) => {
            const isSelected = filters.condition === cond.value;
            return (
              <button
                key={cond.value}
                type="button"
                onClick={() => handleConditionClick(cond.value)}
                className={`flex items-center gap-1.5 px-2.5 py-2 rounded-lg text-xs font-medium border transition-all text-left ${
                  isSelected
                    ? "bg-teal-50 border-brand-teal text-brand-teal font-semibold shadow-sm"
                    : "bg-white border-gray-200 text-gray-700 hover:bg-gray-50 hover:border-gray-300"
                }`}
              >
                <span className={`w-2 h-2 rounded-full flex-shrink-0 ${cond.dotClass}`} />
                <span className="truncate">{cond.label}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* 4. Hierarchical Campus / Pickup Area */}
      <div className="p-4">
        <div className="flex items-center justify-between mb-2.5">
          <div className="flex items-center gap-1.5">
            <MapPin className="w-3.5 h-3.5 text-brand-teal" />
            <h3 className="text-xs font-bold uppercase tracking-wider text-gray-800">
              Campus / Pickup Area
            </h3>
          </div>
          {filters.location && (
            <button
              type="button"
              onClick={() => {
                setLocationInput("");
                onFilterChange({ location: "" });
              }}
              className="text-[11px] font-medium text-brand-teal hover:underline"
            >
              Any
            </button>
          )}
        </div>

        {/* Hierarchical Zone + Area Buttons */}
        <div className="space-y-2 mb-2.5">
          {(activeLocationTree?.children || []).map((zone) => {
            const zoneSelected =
              (filters.location || "").toLowerCase() === zone.name.toLowerCase();
            return (
              <div key={zone.name} className="space-y-1">
                <button
                  type="button"
                  onClick={() => handleCampusClick(zone.name)}
                  className={`w-full flex items-center justify-between px-2 py-1 rounded text-[11px] font-bold transition-colors ${
                    zoneSelected
                      ? "bg-brand-teal text-white"
                      : "bg-gray-100/80 text-gray-700 hover:bg-gray-200/70"
                  }`}
                >
                  <span>{zone.name}</span>
                  {typeof zone.listing_count === "number" && (
                    <span className="text-[10px] opacity-80 tabular-nums">
                      ({zone.listing_count})
                    </span>
                  )}
                </button>
                <div className="flex flex-wrap gap-1 pl-1">
                  {(zone.children || []).map((area) => {
                    const isSelected =
                      (filters.location || "").toLowerCase() === area.name.toLowerCase();
                    return (
                      <button
                        key={area.name}
                        type="button"
                        onClick={() => handleCampusClick(area.name)}
                        className={`px-2 py-0.5 rounded-full text-[11px] font-medium border transition-colors ${
                          isSelected
                            ? "bg-brand-teal text-white border-brand-teal shadow-sm"
                            : "bg-white text-gray-600 border-gray-200 hover:bg-gray-100"
                        }`}
                      >
                        {area.name}
                        {typeof area.listing_count === "number" && area.listing_count > 0
                          ? ` (${area.listing_count})`
                          : ""}
                      </button>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>

        {/* Free-text pickup area input */}
        <form onSubmit={handleApplyLocation} className="flex gap-1.5">
          <input
            type="text"
            value={locationInput}
            onChange={(e) => setLocationInput(e.target.value)}
            placeholder="Custom area (e.g. NSU, BRACU)"
            aria-label="Filter by campus or pickup area"
            className="flex-1 min-w-0 px-2.5 py-1.5 text-xs bg-white border border-gray-300 rounded-md focus:outline-none focus:ring-2 focus:ring-brand-teal focus:border-brand-teal"
          />
          <button
            type="submit"
            className="px-2.5 py-1.5 text-xs font-semibold bg-gray-100 hover:bg-gray-200 text-gray-800 border border-gray-300 rounded-md transition-colors flex-shrink-0"
          >
            Go
          </button>
        </form>
      </div>

      {/* 5. Special Toggles: Auto-Drop & Campus Verified */}
      <div className="p-4 space-y-2.5">
        <h3 className="text-xs font-bold uppercase tracking-wider text-gray-800 mb-2">
          Marketplace Features
        </h3>

        <label
          className={`flex items-start justify-between gap-3 p-2.5 rounded-lg border cursor-pointer transition-all ${
            filters.autodrop
              ? "bg-amber-50 border-amber-300 shadow-sm"
              : "bg-gray-50/70 border-gray-200 hover:bg-gray-50"
          }`}
        >
          <div className="flex items-start gap-2 min-w-0">
            <Clock
              className={`w-4 h-4 mt-0.5 flex-shrink-0 ${
                filters.autodrop ? "text-brand-amber" : "text-gray-400"
              }`}
            />
            <div className="min-w-0">
              <span className="block text-xs font-bold text-gray-900">
                Auto-Drop Active
              </span>
              <span className="block text-[11px] text-gray-500 leading-snug">
                Dutch auction items dropping -5% weekly
              </span>
            </div>
          </div>
          <div className="relative flex-shrink-0 mt-0.5">
            <input
              type="checkbox"
              checked={Boolean(filters.autodrop)}
              onChange={(e) => onFilterChange({ autodrop: e.target.checked })}
              className="sr-only peer"
            />
            <div className="w-9 h-5 bg-gray-300 rounded-full peer peer-checked:bg-brand-amber transition-colors" />
            <div className="absolute left-0.5 top-0.5 w-4 h-4 bg-white rounded-full shadow transition-transform peer-checked:translate-x-4" />
          </div>
        </label>

        <label
          className={`flex items-start justify-between gap-3 p-2.5 rounded-lg border cursor-pointer transition-all ${
            filters.verified
              ? "bg-teal-50 border-teal-300 shadow-sm"
              : "bg-gray-50/70 border-gray-200 hover:bg-gray-50"
          }`}
        >
          <div className="flex items-start gap-2 min-w-0">
            <ShieldCheck
              className={`w-4 h-4 mt-0.5 flex-shrink-0 ${
                filters.verified ? "text-brand-teal" : "text-gray-400"
              }`}
            />
            <div className="min-w-0">
              <span className="block text-xs font-bold text-gray-900">
                Campus Verified Seller
              </span>
              <span className="block text-[11px] text-gray-500 leading-snug">
                Official .edu / .edu.bd verified students
              </span>
            </div>
          </div>
          <div className="relative flex-shrink-0 mt-0.5">
            <input
              type="checkbox"
              checked={Boolean(filters.verified)}
              onChange={(e) => onFilterChange({ verified: e.target.checked })}
              className="sr-only peer"
            />
            <div className="w-9 h-5 bg-gray-300 rounded-full peer peer-checked:bg-brand-teal transition-colors" />
            <div className="absolute left-0.5 top-0.5 w-4 h-4 bg-white rounded-full shadow transition-transform peer-checked:translate-x-4" />
          </div>
        </label>
      </div>

      {/* 6. Clear All Filters Button */}
      <div className="p-4 bg-gray-50/70">
        <button
          type="button"
          onClick={handleReset}
          disabled={activeFilterCount === 0}
          className={`w-full py-2 px-3 rounded-lg text-xs font-bold flex items-center justify-center gap-1.5 border transition-colors ${
            activeFilterCount > 0
              ? "bg-white hover:bg-rose-50 text-rose-600 border-rose-200 shadow-sm"
              : "bg-gray-100 text-gray-400 border-gray-200 cursor-not-allowed"
          }`}
        >
          <RotateCcw className="w-3.5 h-3.5" />
          <span>
            Clear All Filters
            {activeFilterCount > 0 ? ` (${activeFilterCount})` : ""}
          </span>
        </button>
      </div>
    </div>
  );

  return (
    <>
      <div className="lg:hidden mb-4">
        <button
          type="button"
          onClick={() => setMobileOpen((prev) => !prev)}
          className="w-full flex items-center justify-between px-4 py-3 bg-white border border-gray-200 rounded-xl shadow-sm hover:border-gray-300 transition-colors"
          aria-expanded={mobileOpen}
        >
          <span className="flex items-center gap-2 text-sm font-bold text-gray-900">
            <SlidersHorizontal className="w-4 h-4 text-brand-teal" />
            <span>Filter Listings</span>
            {activeFilterCount > 0 && (
              <span className="inline-flex items-center justify-center bg-brand-amber text-white text-[11px] font-black px-2 py-0.5 rounded-full">
                {activeFilterCount}
              </span>
            )}
          </span>
          <span className="flex items-center gap-1 text-xs font-semibold text-brand-teal">
            <span>{mobileOpen ? "Hide" : "Show Filters"}</span>
            {mobileOpen ? (
              <ChevronUp className="w-4 h-4" />
            ) : (
              <ChevronDown className="w-4 h-4" />
            )}
          </span>
        </button>

        {mobileOpen && (
          <div className="fixed inset-0 z-50 lg:hidden flex">
            <div
              className="fixed inset-0 bg-black/50 backdrop-blur-sm"
              onClick={() => setMobileOpen(false)}
              aria-hidden="true"
            />
            <div className="relative ml-auto w-full max-w-xs bg-white h-full shadow-2xl flex flex-col z-10 overflow-hidden">
              <div className="bg-[#131921] text-white px-4 py-3.5 flex items-center justify-between flex-shrink-0">
                <div className="flex items-center gap-2">
                  <SlidersHorizontal className="w-4 h-4 text-brand-amber" />
                  <h2 className="text-sm font-bold">Filters</h2>
                  {activeFilterCount > 0 && (
                    <span className="bg-brand-amber text-white text-[10px] font-black px-1.5 py-0.5 rounded-full">
                      {activeFilterCount}
                    </span>
                  )}
                </div>
                <button
                  type="button"
                  onClick={() => setMobileOpen(false)}
                  className="p-1 rounded hover:bg-white/10 text-gray-300 hover:text-white transition-colors"
                  aria-label="Close filter drawer"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>

              <div className="flex-1 overflow-y-auto">{renderFilterSections()}</div>

              <div className="p-3 border-t border-gray-200 bg-white flex-shrink-0">
                <button
                  type="button"
                  onClick={() => setMobileOpen(false)}
                  className="w-full py-2.5 px-4 bg-brand-teal hover:bg-brand-tealHover text-white text-sm font-bold rounded-lg shadow-sm transition-colors"
                >
                  {totalResults !== null
                    ? `Show ${totalResults} Result${totalResults === 1 ? "" : "s"}`
                    : "Apply & Close"}
                </button>
              </div>
            </div>
          </div>
        )}
      </div>

      <aside className="hidden lg:block w-72 flex-shrink-0">
        <div className="bg-white border border-gray-200 rounded-xl shadow-sm overflow-hidden sticky top-28">
          <div className="bg-[#131921] text-white px-4 py-3 flex items-center justify-between">
            <div className="flex items-center gap-2">
              <SlidersHorizontal className="w-4 h-4 text-brand-amber" />
              <h2 className="text-sm font-bold tracking-tight">Filter Results</h2>
            </div>
            {activeFilterCount > 0 && (
              <span className="bg-brand-amber text-white text-[10px] font-black px-2 py-0.5 rounded-full">
                {activeFilterCount} Active
              </span>
            )}
          </div>
          {renderFilterSections()}
        </div>
      </aside>
    </>
  );
}
