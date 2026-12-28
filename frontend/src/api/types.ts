export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
}

export interface Category {
  id: string;
  name: string;
  parentId: string | null;
  parentName: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Product {
  id: string;
  sku: string;
  name: string;
  description: string | null;
  categoryId: string;
  categoryName: string;
  unitOfMeasure: string;
  unitCost: number;
  sellingPrice: number;
  safetyStock: number;
  defaultReorderQty: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProductInput {
  sku: string;
  name: string;
  description?: string | null;
  categoryId: string;
  unitOfMeasure: string;
  unitCost: number;
  sellingPrice: number;
  safetyStock: number;
  defaultReorderQty: number;
}

export interface UpdateProductInput {
  name?: string;
  description?: string | null;
  categoryId?: string;
  unitOfMeasure?: string;
  unitCost?: number;
  sellingPrice?: number;
  safetyStock?: number;
  defaultReorderQty?: number;
  active?: boolean;
}

export interface Warehouse {
  id: string;
  code: string;
  name: string;
  city: string;
  country: string;
  timezone: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateWarehouseInput {
  code: string;
  name: string;
  city: string;
  country: string;
  timezone: string;
}

export interface UpdateWarehouseInput {
  name?: string;
  city?: string;
  country?: string;
  timezone?: string;
  active?: boolean;
}

export interface Supplier {
  id: string;
  code: string;
  name: string;
  contactEmail: string | null;
  phone: string | null;
  defaultLeadTimeDays: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateSupplierInput {
  code: string;
  name: string;
  contactEmail?: string | null;
  phone?: string | null;
  defaultLeadTimeDays: number;
}

export interface UpdateSupplierInput {
  name?: string;
  contactEmail?: string | null;
  phone?: string | null;
  defaultLeadTimeDays?: number;
  active?: boolean;
}

export interface ProductSupplier {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  supplierId: string;
  supplierCode: string;
  supplierName: string;
  supplierUnitCost: number;
  leadTimeDays: number;
  minOrderQty: number;
  preferred: boolean;
}

export interface LinkProductSupplierInput {
  productId: string;
  supplierUnitCost: number;
  leadTimeDays: number;
  minOrderQty: number;
  preferred: boolean;
}

export interface InventoryBalance {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
  safetyStock: number;
  belowSafetyStock: boolean;
  updatedAt: string;
}

/** Matches our Spring Boot RFC 7807 ProblemDetail payload. */
export interface ProblemDetailPayload {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  traceId?: string;
  errors?: Record<string, string>;
}

export type RoleName = 'ADMIN' | 'WAREHOUSE_MANAGER' | 'PROCUREMENT' | 'ANALYST';

export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
  active: boolean;
  roles: RoleName[];
  createdAt: string;
  updatedAt: string;
}

export interface AuthTokenResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface RoleOption {
  id: string;
  name: RoleName;
  description: string | null;
}

export interface CreateUserInput {
  email: string;
  fullName: string;
  password: string;
  roles: RoleName[];
}

export interface UpdateUserInput {
  fullName?: string;
  active?: boolean;
  roles?: RoleName[];
}

export interface AuditLogEntry {
  id: string;
  actorId: string | null;
  actorEmail: string | null;
  action: string;
  entityType: string;
  entityId: string | null;
  beforeState: Record<string, unknown> | null;
  afterState: Record<string, unknown> | null;
  traceId: string | null;
  createdAt: string;
}
