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
  requestedRole: RoleName | null;
  approvalStatus: 'APPROVED' | 'PENDING' | 'REJECTED';
  createdAt: string;
  updatedAt: string;
}

export interface AuthTokenResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface AuthConfigResponse {
  selfSignupEnabled: boolean;
  emailResetEnabled: boolean;
}

export interface RegisterInput {
  fullName: string;
  email: string;
  password: string;
  requestedRole: RoleName;
}

export interface RegisterResponse {
  pendingApproval: boolean;
  message: string;
  accessToken: string | null;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface ForgotPasswordResponse {
  message: string;
  emailDeliveryConfigured: boolean;
}

export interface ResetPasswordInput {
  token: string;
  newPassword: string;
}

export interface ChangePasswordInput {
  currentPassword: string;
  newPassword: string;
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

export interface StockMovement {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  movementType: string;
  quantityDelta: number;
  balanceAfter: number;
  referenceType: string;
  referenceId: string | null;
  idempotencyKey: string | null;
  reason: string | null;
  performedBy: string | null;
  createdAt: string;
}

export interface StockAdjustmentInput {
  productId: string;
  warehouseId: string;
  movementType: 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT';
  quantity: number;
  reason: string;
}

export interface StockTransferInput {
  productId: string;
  fromWarehouseId: string;
  toWarehouseId: string;
  quantity: number;
  reason?: string;
}

export interface ReorderAlert {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  alertType: 'LOW_STOCK' | 'STOCKOUT';
  severity: 'MEDIUM' | 'HIGH' | 'CRITICAL';
  currentAvailableQty: number;
  safetyStockQty: number;
  suggestedOrderQty: number;
  status: 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED';
  createdAt: string;
  resolvedAt: string | null;
}

export interface PurchaseOrderItem {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  orderedQty: number;
  receivedQty: number;
  remainingQty: number;
  unitCost: number;
}

export interface PurchaseOrder {
  id: string;
  poNumber: string;
  supplierId: string;
  supplierCode: string;
  supplierName: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  status: 'DRAFT' | 'SUBMITTED' | 'PARTIALLY_RECEIVED' | 'RECEIVED' | 'CANCELLED';
  expectedDeliveryDate: string | null;
  totalAmount: number;
  notes: string | null;
  items: PurchaseOrderItem[];
  createdAt: string;
  updatedAt: string;
}

export interface CreatePurchaseOrderInput {
  supplierId: string;
  warehouseId: string;
  expectedDeliveryDate?: string | null;
  notes?: string | null;
  items: Array<{ productId: string; orderedQty: number; unitCost: number }>;
}

export interface ReceivePurchaseOrderInput {
  items: Array<{ productId: string; quantity: number }>;
  notes?: string | null;
}

export interface SalesOrderItem {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  quantity: number;
  unitPrice: number;
}

export interface SalesOrder {
  id: string;
  orderNumber: string;
  warehouseId: string;
  warehouseCode: string;
  status: string;
  source: 'LIVE' | 'HISTORICAL_IMPORT';
  orderDate: string;
  totalAmount: number;
  notes: string | null;
  items: SalesOrderItem[];
  createdAt: string;
}

export interface CreateSalesOrderInput {
  warehouseId: string;
  orderDate?: string | null;
  notes?: string | null;
  items: Array<{ productId: string; quantity: number; unitPrice?: number }>;
}

export interface CsvImportResult {
  importedRows: number;
  skippedRows: number;
  errors: string[];
}

export interface WarehouseMetric {
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  totalUnits: number;
  inventoryValue: number;
}

export interface CategoryMetric {
  categoryName: string;
  skuCount: number;
  totalUnits: number;
  inventoryValue: number;
}

export interface DailySalesPoint {
  date: string;
  unitsSold: number;
  revenue: number;
}

export interface DashboardSummary {
  totalInventoryValue: number;
  activeSkuCount: number;
  activeWarehouseCount: number;
  activeSupplierCount: number;
  openPoCount: number;
  openAlertsCount: number;
  criticalAlertsCount: number;
  lowStockBalanceCount: number;
  warehouseBreakdown: WarehouseMetric[];
  categoryBreakdown: CategoryMetric[];
  recentDailySales: DailySalesPoint[];
  computedAt: string;
  dataSource: 'CACHE' | 'DATABASE';
  queryTimeMs: number;
}

export interface ForecastHistoryPoint {
  date: string;
  quantity: number;
}

export interface ForecastPoint {
  date: string;
  predictedQty: number;
  lowerBound: number;
  upperBound: number;
}

export interface ForecastResponse {
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  horizonDays: number;
  currentAvailableQty: number;
  currentSafetyStock: number;
  recommendedSafetyStock: number;
  recommendedReorderPoint: number;
  daysOfSupplyRemaining: number | null;
  modelName: string;
  modelVersion: string;
  confidenceLevel: 'LOW' | 'MEDIUM' | 'HIGH';
  mae: number | null;
  source: 'LIVE_AI' | 'CACHE' | 'DB' | 'FALLBACK_DB' | 'FALLBACK_BASELINE';
  stale: boolean;
  notes: string | null;
  generatedAt: string;
  recentHistory: ForecastHistoryPoint[];
  points: ForecastPoint[];
}

export interface DemandAnomaly {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  warehouseCode: string;
  anomalyDate: string;
  actualQty: number;
  expectedQty: number;
  score: number;
  severity: 'MEDIUM' | 'HIGH';
  explanation: string;
  detectedAt: string;
}
