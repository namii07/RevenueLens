
import React, { useState } from "react";
import {
  Plus,
  Search,
  Package,
  Trash2,
  Tag,
  Boxes,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import Modal from "../components/common/Modal";
import "./Products.css";

const initialProducts = [
  {
    id: 1,
    name: "Wireless Headphones",
    sku: "PRD-001",
    category: "Electronics",
    price: 2499,
    stock: 85,
  },
  {
    id: 2,
    name: "Smart Watch",
    sku: "PRD-002",
    category: "Electronics",
    price: 3999,
    stock: 42,
  },
  {
    id: 3,
    name: "Office Chair",
    sku: "PRD-003",
    category: "Furniture",
    price: 5499,
    stock: 8,
  },
  {
    id: 4,
    name: "Notebook Set",
    sku: "PRD-004",
    category: "Stationery",
    price: 299,
    stock: 120,
  },
];

const emptyForm = {
  name: "",
  sku: "",
  category: "",
  price: "",
  stock: "",
};

function Products() {
  const [products, setProducts] = useState(initialProducts);
  const [search, setSearch] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("All");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [formData, setFormData] = useState(emptyForm);

  const categories = [
    "All",
    ...new Set(products.map((product) => product.category)),
  ];

  const filteredProducts = products.filter((product) => {
    const matchesSearch =
      `${product.name} ${product.sku} ${product.category}`
        .toLowerCase()
        .includes(search.toLowerCase());

    const matchesCategory =
      categoryFilter === "All" ||
      product.category === categoryFilter;

    return matchesSearch && matchesCategory;
  });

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

  const handleCreate = (event) => {
    event.preventDefault();

    const newProduct = {
      ...formData,
      id: Date.now(),
      price: Number(formData.price),
      stock: Number(formData.stock),
    };

    setProducts((previous) => [...previous, newProduct]);
    setFormData(emptyForm);
    setIsModalOpen(false);
  };

  const handleDelete = (id) => {
    if (!window.confirm("Delete this product?")) return;

    setProducts((previous) =>
      previous.filter((product) => product.id !== id)
    );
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
          <Button onClick={() => setIsModalOpen(true)}>
            <Plus size={17} />
            Add Product
          </Button>
        }
      />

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
                (total, product) => total + product.stock,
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
            <h3>{categories.length - 1}</h3>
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
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>

        <select
          className="products-filter"
          value={categoryFilter}
          onChange={(event) => setCategoryFilter(event.target.value)}
        >
          {categories.map((category) => (
            <option key={category} value={category}>
              {category === "All" ? "All Categories" : category}
            </option>
          ))}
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
            {filteredProducts.map((product) => (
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
                  {formatCurrency(product.price)}
                </td>
                <td>{product.stock}</td>

                <td>
                  <span
                    className={`product-stock-status ${
                      product.stock === 0
                        ? "out"
                        : product.stock <= 10
                        ? "low"
                        : "available"
                    }`}
                  >
                    {getStockStatus(product.stock)}
                  </span>
                </td>

                <td>
                  <button
                    className="product-delete-button"
                    onClick={() => handleDelete(product.id)}
                    aria-label={`Delete ${product.name}`}
                  >
                    <Trash2 size={16} />
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>

        {filteredProducts.length === 0 && (
          <div className="products-empty">
            <Package size={32} />
            <h3>No products found</h3>
            <p>Try changing your search or category filter.</p>
          </div>
        )}
      </div>

      <Modal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        title="Add New Product"
      >
        <form onSubmit={handleCreate}>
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

          <Button type="submit" block>
            Add Product
          </Button>
        </form>
      </Modal>
    </div>
  );
}

export default Products;
