import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  Plus,
  Search,
  Package,
  Trash2,
  Tag,
  Boxes,
  Pencil,
  AlertCircle,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Products.css";
import productService from "../services/productService";
import { useBusiness } from "../context/BusinessContext";

const emptyForm = {
  name: "",
  sku: "",
  category: "",
  price: "",
  stock: "",
  description: "",
};

const PAGE_SIZE = 10;

function Products() {
  const { activeBusinessId } = useBusiness();
  const [products, setProducts] = useState([]);
  const [search, setSearch] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("All");
  const [sortBy, setSortBy] = useState("name-asc");
  const [page, setPage] = useState(1);
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [formData, setFormData] = useState(emptyForm);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [pageError, setPageError] = useState("");

  const loadProducts = useCallback(async () => {
    if (!activeBusinessId) {
      setProducts([]);
      return;
    }
    setLoading(true);
    setPageError("");
    try {
      const items = await productService.list(Number(activeBusinessId));
      setProducts(Array.isArray(items) ? items : []);
    } catch (error) {
      setPageError(
        error.response?.data?.message || "Unable to load products."
      );
    } finally {
      setLoading(false);
    }
  }, [activeBusinessId]);

  useEffect(() => {
    setPage(1);
    loadProducts();
  }, [loadProducts]);

  const categories = [
    "All",
    ...new Set(products.map((product) => product.category).filter(Boolean)),
  ];

  const sortedProducts = useMemo(() => {
    const filtered = products.filter((product) => {
      const matchesSearch =
        `${product.name} ${product.sku} ${product.category}`
          .toLowerCase()
          .includes(search.toLowerCase());

      const matchesCategory =
        categoryFilter === "All" ||
        product.category === categoryFilter;

      return matchesSearch && matchesCategory;
    });

    return [...filtered].sort((a, b) => {
      const priceA = Number(a.price ?? a.costPrice ?? 0);
      const priceB = Number(b.price ?? b.costPrice ?? 0);
      const stockA = Number(a.stock ?? 0);
      const stockB = Number(b.stock ?? 0);
      switch (sortBy) {
        case "name-desc":
          return String(b.name || "").localeCompare(String(a.name || ""));
        case "price-desc":
          return priceB - priceA;
        case "price-asc":
          return priceA - priceB;
        case "stock-asc":
          return stockA - stockB;
        case "stock-desc":
          return stockB - stockA;
        default:
          return String(a.name || "").localeCompare(String(b.name || ""));
      }
    });
  }, [products, search, categoryFilter, sortBy]);

  const totalPages = Math.max(1, Math.ceil(sortedProducts.length / PAGE_SIZE));
  const currentPage = Math.min(page, totalPages);
  const paginatedProducts = sortedProducts.slice(
    (currentPage - 1) * PAGE_SIZE,
    currentPage * PAGE_SIZE
  );

  const formatCurrency = (value) =>
    new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      maximumFractionDigits: 2,
    }).format(value);

  const handleChange = (event) => {
    const { name, value } = event.target;

    setFormData((previous) => ({
      ...previous,
      [name]: value,
    }));
  };

  const openCreateModal = () => {
    setEditingProduct(null);
    setFormData(emptyForm);
    setIsModalOpen(true);
  };

  const openEditModal = (product) => {
    setEditingProduct(product);
    setFormData({
      name: product.name || "",
      sku: product.sku || "",
      category: product.category || "",
      price: String(product.price ?? product.costPrice ?? ""),
      stock: String(product.stock ?? 0),
      description: product.description || "",
    });
    setIsModalOpen(true);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!activeBusinessId) {
      setPageError("Select a business before adding a product.");
      return;
    }

    const price = Number(formData.price);
    const stock = Number(formData.stock || 0);
    if (Number.isNaN(price) || price <= 0) {
      toast.error("Unit price must be greater than zero.");
      return;
    }
    if (!Number.isInteger(stock) || stock < 0) {
      toast.error("Stock must be a non-negative whole number.");
      return;
    }

    const payload = {
      name: formData.name.trim(),
      sku: formData.sku.trim(),
      category: formData.category,
      costPrice: price,
      stock,
      description: (formData.description || "").trim(),
    };

    setSaving(true);
    setPageError("");
    try {
      if (editingProduct) {
        await productService.update(editingProduct.id, payload);
        toast.success("Product updated.");
      } else {
        await productService.create(Number(activeBusinessId), payload);
        toast.success("Product created.");
      }
      await loadProducts();
      setFormData(emptyForm);
      setEditingProduct(null);
      setIsModalOpen(false);
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to save product.";
      setPageError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id) => {
    if (!window.confirm("Delete this product?")) return;
    try {
      await productService.delete(id);
      setProducts((previous) => previous.filter((product) => product.id !== id));
      toast.success("Product deleted.");
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to delete product.";
      setPageError(msg);
      toast.error(msg);
    }
  };

  const getStockStatus = (stock) => {
    if (stock === 0) return "Out of stock";
    if (stock <= 10) return "Low stock";
    return "In stock";
  };

  return (
    <div className="products-page">
      <PageHeader
        title="Products"
        description="Manage your product catalogue, pricing and inventory."
        action={
          <Button onClick={openCreateModal} disabled={!activeBusinessId}>
            <Plus size={17} />
            Add Product
          </Button>
        }
      />

      {pageError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{pageError}</span>
        </div>
      )}

      <div className="products-summary">
        <div className="product-summary-card">
          <div className="product-summary-icon">
            <Package size={21} />
          </div>
          <div>
            <span>Total Products</span>
            <h3>{products.length}</h3>
          </div>
        </div>

        <div className="product-summary-card">
          <div className="product-summary-icon">
            <Boxes size={21} />
          </div>
          <div>
            <span>Total Units</span>
            <h3>
              {products.reduce(
                (total, product) => total + Number(product.stock || 0),
                0
              )}
            </h3>
          </div>
        </div>

        <div className="product-summary-card">
          <div className="product-summary-icon">
            <Tag size={21} />
          </div>
          <div>
            <span>Categories</span>
            <h3>{Math.max(categories.length - 1, 0)}</h3>
          </div>
        </div>
      </div>

      <div className="products-toolbar">
        <div className="products-search">
          <Search size={18} />
          <input
            type="text"
            placeholder="Search products or SKU..."
            value={search}
            onChange={(event) => {
              setSearch(event.target.value);
              setPage(1);
            }}
          />
        </div>

        <select
          className="products-filter"
          aria-label="Filter by category"
          value={categoryFilter}
          onChange={(event) => {
            setCategoryFilter(event.target.value);
            setPage(1);
          }}
        >
          {categories.map((category) => (
            <option key={category} value={category}>
              {category === "All" ? "All Categories" : category}
            </option>
          ))}
        </select>

        <select
          className="products-filter"
          aria-label="Sort products"
          value={sortBy}
          onChange={(event) => setSortBy(event.target.value)}
        >
          <option value="name-asc">Name (A–Z)</option>
          <option value="name-desc">Name (Z–A)</option>
          <option value="price-desc">Price (High–Low)</option>
          <option value="price-asc">Price (Low–High)</option>
          <option value="stock-asc">Stock (Low–High)</option>
          <option value="stock-desc">Stock (High–Low)</option>
        </select>
      </div>

      <div className="products-table-container">
        <table className="products-table">
          <thead>
            <tr>
              <th>Product</th>
              <th>SKU</th>
              <th>Category</th>
              <th>Unit Price</th>
              <th>Stock</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>

          <tbody>
            {paginatedProducts.map((product) => (
              <tr key={product.id}>
                <td>
                  <div className="product-name-cell">
                    <div className="product-table-icon">
                      <Package size={17} />
                    </div>
                    <strong>{product.name}</strong>
                  </div>
                </td>

                <td>{product.sku}</td>
                <td>{product.category}</td>
                <td className="product-price">
                  {formatCurrency(Number(product.price ?? product.costPrice ?? 0))}
                </td>
                <td>{product.stock ?? 0}</td>

                <td>
                  <span
                    className={`product-stock-status ${
                      (product.stock ?? 0) === 0
                        ? "out"
                        : (product.stock ?? 0) <= 10
                        ? "low"
                        : "available"
                    }`}
                  >
                    {getStockStatus(product.stock ?? 0)}
                  </span>
                </td>

                <td>
                  <div style={{ display: "inline-flex", gap: "4px" }}>
                    <button
                      type="button"
                      className="product-delete-button"
                      style={{ color: "var(--color-slate)" }}
                      onClick={() => openEditModal(product)}
                      aria-label={`Edit ${product.name}`}
                    >
                      <Pencil size={15} />
                    </button>
                    <button
                      type="button"
                      className="product-delete-button"
                      onClick={() => handleDelete(product.id)}
                      aria-label={`Delete ${product.name}`}
                    >
                      <Trash2 size={16} />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>

        {loading && (
          <div className="products-empty">
            <p>Loading products…</p>
          </div>
        )}

        {!loading && sortedProducts.length === 0 && (
          <div className="products-empty">
            <Package size={32} />
            <h3>No products found</h3>
            <p>Try changing your search or add a new product.</p>
          </div>
        )}

        {sortedProducts.length > PAGE_SIZE && (
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", padding: "12px 16px", borderTop: "1px solid var(--color-border)", fontSize: "12px" }}>
            <span>
              Page {currentPage} of {totalPages} ({sortedProducts.length} products)
            </span>
            <div style={{ display: "flex", gap: "8px" }}>
              <Button variant="secondary" disabled={currentPage <= 1} onClick={() => setPage((p) => Math.max(1, p - 1))}>
                Previous
              </Button>
              <Button variant="secondary" disabled={currentPage >= totalPages} onClick={() => setPage((p) => Math.min(totalPages, p + 1))}>
                Next
              </Button>
            </div>
          </div>
        )}
      </div>

      <Modal
        isOpen={isModalOpen}
        onClose={() => {
          setIsModalOpen(false);
          setEditingProduct(null);
        }}
        title={editingProduct ? "Edit Product" : "Add New Product"}
      >
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label className="form-label">Product name</label>
            <input
              className="form-input"
              name="name"
              value={formData.name}
              onChange={handleChange}
              placeholder="Enter product name"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">SKU</label>
            <input
              className="form-input"
              name="sku"
              value={formData.sku}
              onChange={handleChange}
              placeholder="Enter product SKU"
              required
            />
          </div>

          <div className="form-group">
            <label className="form-label">Category</label>
            <select
              className="form-select"
              name="category"
              value={formData.category}
              onChange={handleChange}
              required
            >
              <option value="">Select category</option>
              <option value="Electronics">Electronics</option>
              <option value="Furniture">Furniture</option>
              <option value="Stationery">Stationery</option>
              <option value="Clothing">Clothing</option>
              <option value="Food">Food</option>
              <option value="Other">Other</option>
            </select>
          </div>

          <div className="form-row">
            <div className="form-group">
              <label className="form-label">Unit price (₹)</label>
              <input
                className="form-input"
                type="number"
                name="price"
                min="0.01"
                step="0.01"
                value={formData.price}
                onChange={handleChange}
                placeholder="0.00"
                required
              />
            </div>

            <div className="form-group">
              <label className="form-label">Stock quantity</label>
              <input
                className="form-input"
                type="number"
                name="stock"
                min="0"
                step="1"
                value={formData.stock}
                onChange={handleChange}
                placeholder="0"
                required
              />
            </div>
          </div>

          <div className="form-group">
            <label className="form-label">Description</label>
            <textarea
              className="form-textarea"
              name="description"
              value={formData.description}
              onChange={handleChange}
              placeholder="Optional product description"
              maxLength={1000}
              rows="2"
            />
          </div>

          <Button type="submit" loading={saving}>
            {editingProduct ? "Update Product" : "Add Product"}
          </Button>
        </form>
      </Modal>
    </div>
  );
}

export default Products;
