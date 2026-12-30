export interface UserInfo {
  id: string;
  username: string;
  email: string;
  fullName: string;
  roles: string[];
}

export interface ModulePermission {
  code: string;
  name: string;
  description?: string;
  category: string;
  icon?: string;
  route?: string;
  entityName?: string;
  sortOrder: number;
  canList: boolean;
  canRead: boolean;
  canCreate: boolean;
  canUpdate: boolean;
  canDelete: boolean;
}

export interface AuthState {
  user: UserInfo;
  modules: ModulePermission[];
  permissions: Record<string, { list: boolean; read: boolean; create: boolean; update: boolean; delete: boolean }>;
}

export interface MetaField {
  id?: string;
  fieldName: string;
  columnName: string;
  displayName: string;
  dataType: string;
  length?: number | null;
  nullable: boolean;
  uniqueValue: boolean;
  defaultValue?: string | null;
  enumOptions?: string[];
  indexed: boolean;
  listVisible: boolean;
  formVisible: boolean;
  readOnly: boolean;
  readOnlyOnUpdate?: boolean;
  sortOrder: number;
}

export interface MetaRelation {
  id?: string;
  name: string;
  sourceEntityName: string;
  sourceTableName?: string;
  sourceDisplayName?: string;
  sourcePluralName?: string;
  sourceDisplayField?: string;
  targetEntityName: string;
  targetTableName?: string;
  targetDisplayName?: string;
  targetPluralName?: string;
  relationType: 'ONE_TO_ONE' | 'ONE_TO_MANY' | 'MANY_TO_ONE' | 'MANY_TO_MANY' | string;
  sourceColumn: string;
  targetColumn: string;
  joinTable?: string | null;
  joinSourceColumn?: string | null;
  joinTargetColumn?: string | null;
  displayLabel: string;
  inverseLabel?: string | null;
  targetDisplayField: string;
  onDeleteAction: string;
}

export interface MetaValidationRule {
  id?: string;
  fieldName: string;
  ruleType: string;
  ruleValue?: string | null;
  errorMessage: string;
  active: boolean;
}

export interface MetaForm {
  id?: string;
  formCode: string;
  entityName: string;
  name: string;
  description?: string;
  isDefault: boolean;
  layout: {
    columns?: number;
    sections: Array<{ title: string; columns?: number; fields: string[] }>;
    relatedTabs?: Array<{ entityName: string; relationField: string; label: string }>;
  };
  status?: string;
  currentVersion?: number;
}

export interface MetaEntityBundle {
  id: string;
  entityName: string;
  tableName: string;
  displayName: string;
  pluralName: string;
  description?: string;
  moduleCode?: string;
  icon?: string;
  displayField: string;
  status: string;
  deployed: boolean;
  systemEntity: boolean;
  currentVersion: number;
  fieldCount?: number;
  relationCount?: number;
  validationCount?: number;
  fields: MetaField[];
  relations: MetaRelation[];
  validations: MetaValidationRule[];
  forms: MetaForm[];
}

export interface MetaVersion {
  id: string;
  artifactType: string;
  artifactKey: string;
  versionNumber: number;
  status: string;
  changeSummary: string;
  payload: any;
  createdBy: string;
  createdAt: string;
  publishedAt?: string;
}

export interface PagedResponse<T = any> {
  content: T[];
  totalElements: number;
  page: number;
  size: number;
}
