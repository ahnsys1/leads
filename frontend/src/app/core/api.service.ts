import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { API_BASE } from './auth.service';
import { MetaEntityBundle, MetaForm, MetaVersion, PagedResponse } from './models';

@Injectable({ providedIn: 'root' })
export class ApiService {
  constructor(private http: HttpClient) {}

  listEntities(): Promise<MetaEntityBundle[]> {
    return firstValueFrom(this.http.get<MetaEntityBundle[]>(`${API_BASE}/metadata/entities`));
  }
  getEntity(entityName: string): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.get<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}`));
  }
  createEntity(body: any): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.post<MetaEntityBundle>(`${API_BASE}/metadata/entities`, body));
  }
  updateEntity(entityName: string, body: any): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.put<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}`, body));
  }
  deleteEntity(entityName: string, dropTable = false): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/metadata/entities/${entityName}?dropTable=${dropTable}`));
  }
  saveField(entityName: string, field: any): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.post<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}/fields`, field));
  }
  deleteField(entityName: string, fieldId: string): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.delete<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}/fields/${fieldId}`));
  }
  createRelation(body: any): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.post<MetaEntityBundle>(`${API_BASE}/metadata/relations`, body));
  }
  deleteRelation(relationId: string): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.delete<MetaEntityBundle>(`${API_BASE}/metadata/relations/${relationId}`));
  }
  saveValidation(entityName: string, rule: any): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.post<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}/validations`, rule));
  }
  deleteValidation(entityName: string, ruleId: string): Promise<MetaEntityBundle> {
    return firstValueFrom(this.http.delete<MetaEntityBundle>(`${API_BASE}/metadata/entities/${entityName}/validations/${ruleId}`));
  }
  deployEntity(entityName: string, summary?: string): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/entities/${entityName}/deploy`, { summary }));
  }

  listForms(entityName?: string): Promise<MetaForm[]> {
    const params = entityName ? new HttpParams().set('entityName', entityName) : undefined;
    return firstValueFrom(this.http.get<MetaForm[]>(`${API_BASE}/metadata/forms`, { params }));
  }
  saveForm(body: any, publish = true): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/forms?publish=${publish}`, body));
  }

  listWorkflows(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/metadata/workflows`));
  }
  saveWorkflow(body: any, publish = true): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/workflows?publish=${publish}`, body));
  }
  listWorkflowExecutions(limit = 50): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/workflows/executions?limit=${limit}`));
  }

  dashboard(): Promise<any> {
    return firstValueFrom(this.http.get(`${API_BASE}/reports/dashboard`));
  }
  listReports(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/metadata/reports`));
  }
  saveReport(body: any, publish = true): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/reports?publish=${publish}`, body));
  }
  runReport(reportCode: string): Promise<any> {
    return firstValueFrom(this.http.get(`${API_BASE}/reports/run/${reportCode}`));
  }

  // Screens (Customizable UI)
  listScreens(screenType?: string): Promise<any[]> {
    const params = screenType ? new HttpParams().set('screenType', screenType) : undefined;
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/metadata/screens`, { params }));
  }
  getScreen(screenCode: string): Promise<any> {
    return firstValueFrom(this.http.get(`${API_BASE}/metadata/screens/${screenCode}`));
  }
  saveScreen(body: any, publish = true): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/screens?publish=${publish}`, body));
  }

  // Localization (i18n)
  listLanguages(includeInactive = true): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/i18n/languages?includeInactive=${includeInactive}`));
  }
  saveLanguage(body: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/i18n/languages`, body));
  }
  listTranslations(opts: { lang?: string; category?: string; search?: string } = {}): Promise<any[]> {
    let params = new HttpParams();
    if (opts.lang) params = params.set('lang', opts.lang);
    if (opts.category) params = params.set('category', opts.category);
    if (opts.search) params = params.set('search', opts.search);
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/i18n/translations`, { params }));
  }
  upsertTranslation(body: any): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/i18n/translations`, body));
  }
  deleteTranslation(id: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/i18n/translations/${id}`));
  }

  listData(entityName: string, opts: { page?: number; size?: number; search?: string; searchFields?: string[]; sortBy?: string; sortDir?: string; filters?: Record<string, string> } = {}): Promise<PagedResponse> {
    let params = new HttpParams()
      .set('page', String(opts.page ?? 0))
      .set('size', String(opts.size ?? 50))
      .set('sortDir', opts.sortDir ?? 'desc');
    if (opts.search) params = params.set('search', opts.search);
    if (opts.searchFields?.length) params = params.set('searchFields', opts.searchFields.join(','));
    if (opts.sortBy) params = params.set('sortBy', opts.sortBy);
    if (opts.filters) {
      for (const [k, v] of Object.entries(opts.filters)) {
        if (v) params = params.set(`filter.${k}`, v);
      }
    }
    return firstValueFrom(this.http.get<PagedResponse>(`${API_BASE}/data/${entityName}`, { params }));
  }
  getRecord(entityName: string, id: string): Promise<any> {
    return firstValueFrom(this.http.get(`${API_BASE}/data/${entityName}/${id}`));
  }
  createRecord(entityName: string, body: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/data/${entityName}`, body));
  }
  updateRecord(entityName: string, id: string, body: any): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/data/${entityName}/${id}`, body));
  }
  deleteRecord(entityName: string, id: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/data/${entityName}/${id}`));
  }
  lookup(entityName: string, search?: string, includeId?: string): Promise<Array<{ value: string; label: string }>> {
    let params = new HttpParams();
    if (search?.trim()) params = params.set('search', search.trim());
    if (includeId?.trim()) params = params.set('includeId', includeId.trim());
    return firstValueFrom(this.http.get<Array<{ value: string; label: string }>>(`${API_BASE}/data/${entityName}/lookup`, { params }));
  }
  getManyToManyLinks(entityName: string, id: string, relationName: string): Promise<{ relation: any; otherEntityName: string; otherDisplayField: string; items: Array<{ id: string; label: string }> }> {
    return firstValueFrom(this.http.get<any>(`${API_BASE}/data/${entityName}/${id}/relations/${relationName}`));
  }
  updateManyToManyLinks(entityName: string, id: string, relationName: string, targetIds: string[]): Promise<{ relation: any; otherEntityName: string; otherDisplayField: string; items: Array<{ id: string; label: string }> }> {
    return firstValueFrom(this.http.put<any>(`${API_BASE}/data/${entityName}/${id}/relations/${relationName}`, { targetIds }));
  }
  convertLead(leadId: string, opportunityName?: string): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/leads/${leadId}/convert`, { opportunityName }));
  }

  listVersions(artifactType: string, artifactKey?: string): Promise<MetaVersion[]> {
    let params = new HttpParams().set('artifactType', artifactType);
    if (artifactKey) params = params.set('artifactKey', artifactKey);
    return firstValueFrom(this.http.get<MetaVersion[]>(`${API_BASE}/metadata/versions`, { params }));
  }
  applyVersion(versionId: string): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/versions/${versionId}/apply`, {}));
  }
  listDeployments(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/metadata/deployments`));
  }
  exportBundle(): Promise<any> {
    return firstValueFrom(this.http.get(`${API_BASE}/metadata/bundle/export`));
  }
  importBundle(bundle: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/metadata/bundle/import`, bundle));
  }

  listRoles(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/rbac/roles`));
  }
  createRole(body: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/rbac/roles`, body));
  }
  deleteRole(roleId: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/rbac/roles/${roleId}`));
  }
  listModules(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/rbac/modules`));
  }
  createModule(body: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/rbac/modules`, body));
  }
  deleteModule(moduleId: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/rbac/modules/${moduleId}`));
  }
  getRolePermissions(roleId: string): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/rbac/roles/${roleId}/permissions`));
  }
  saveRolePermissions(roleId: string, items: any[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/rbac/roles/${roleId}/permissions`, items));
  }
  listUsers(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/rbac/users`));
  }
  createUser(body: any): Promise<any> {
    return firstValueFrom(this.http.post(`${API_BASE}/rbac/users`, body));
  }
  updateUserRoles(userId: string, roles: string[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/rbac/users/${userId}/roles`, { roles }));
  }

  // Users Administration
  listAdminUsers(search?: string): Promise<any[]> {
    const params = search?.trim() ? new HttpParams().set('search', search.trim()) : undefined;
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/users`, { params }));
  }
  listAdminUserRoles(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/users/roles`));
  }
  createAdminUser(body: { username: string; fullName: string; email: string; password: string; active: boolean; roles: string[] }): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/users`, body));
  }
  updateAdminUser(userId: string, body: { fullName: string; email: string; active: boolean; roles: string[] }): Promise<any> {
    return firstValueFrom(this.http.put<any>(`${API_BASE}/users/${userId}`, body));
  }
  resetAdminUserPassword(userId: string, password: string): Promise<any> {
    return firstValueFrom(this.http.put<any>(`${API_BASE}/users/${userId}/password`, { password }));
  }
  deleteAdminUser(userId: string): Promise<any> {
    return firstValueFrom(this.http.delete<any>(`${API_BASE}/users/${userId}`));
  }

  // Groups (M:N: users <-> groups <-> leads)
  listGroups(): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/groups`));
  }
  getGroup(groupId: string): Promise<any> {
    return firstValueFrom(this.http.get<any>(`${API_BASE}/groups/${groupId}`));
  }
  listGroupUsers(search?: string): Promise<any[]> {
    const params = search?.trim() ? new HttpParams().set('search', search.trim()) : undefined;
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/groups/users`, { params }));
  }
  createGroup(body: { name: string; description?: string; userIds?: string[] }): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/groups`, body));
  }
  updateGroup(groupId: string, body: { name: string; description?: string }): Promise<any> {
    return firstValueFrom(this.http.put<any>(`${API_BASE}/groups/${groupId}`, body));
  }
  deleteGroup(groupId: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/groups/${groupId}`));
  }
  updateGroupMembers(groupId: string, userIds: string[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/groups/${groupId}/members`, { userIds }));
  }
  addGroupMember(groupId: string, userId: string): Promise<{ groupId: string; members: any[] }> {
    return firstValueFrom(this.http.post<{ groupId: string; members: any[] }>(`${API_BASE}/groups/${groupId}/members/${userId}`, {}));
  }
  removeGroupMember(groupId: string, userId: string): Promise<{ groupId: string; members: any[] }> {
    return firstValueFrom(this.http.delete<{ groupId: string; members: any[] }>(`${API_BASE}/groups/${groupId}/members/${userId}`));
  }
  updateGroupLeads(groupId: string, leadIds: string[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/groups/${groupId}/leads`, { leadIds }));
  }
  getLeadGroups(leadId: string): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/leads/${leadId}/groups`));
  }
  updateLeadGroups(leadId: string, groupIds: string[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/leads/${leadId}/groups`, { groupIds }));
  }
  getOpportunityGroups(opportunityId: string): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/opportunities/${opportunityId}/groups`));
  }
  updateOpportunityGroups(opportunityId: string, groupIds: string[]): Promise<any> {
    return firstValueFrom(this.http.put(`${API_BASE}/opportunities/${opportunityId}/groups`, { groupIds }));
  }

  // Opportunity documents (.pdf, .docx, .pptx stored in PostgreSQL)
  listOpportunityDocuments(opportunityId: string): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/opportunities/${opportunityId}/documents`));
  }
  uploadOpportunityDocument(opportunityId: string, file: File, description: string): Promise<any> {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('description', description || '');
    return firstValueFrom(this.http.post<any>(`${API_BASE}/opportunities/${opportunityId}/documents`, formData));
  }
  downloadOpportunityDocument(opportunityId: string, documentId: string): Promise<Blob> {
    return firstValueFrom(this.http.get(`${API_BASE}/opportunities/${opportunityId}/documents/${documentId}/download`, { responseType: 'blob' }));
  }
  deleteOpportunityDocument(opportunityId: string, documentId: string): Promise<any> {
    return firstValueFrom(this.http.delete(`${API_BASE}/opportunities/${opportunityId}/documents/${documentId}`));
  }

  // Opportunity chat
  getOpportunityChatStatus(ids: string[]): Promise<Record<string, { opportunityId: string; messageCount: number; unreadCount: number; hasUnread: boolean; lastMessageAt: string | null }>> {
    if (!ids.length) return Promise.resolve({});
    const params = new HttpParams().set('ids', ids.join(','));
    return firstValueFrom(this.http.get<any>(`${API_BASE}/opportunities/chat/status`, { params }));
  }
  getOpportunityChatMessages(opportunityId: string, markRead = true): Promise<any[]> {
    const params = new HttpParams().set('markRead', String(markRead));
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/opportunities/${opportunityId}/chat`, { params }));
  }
  postOpportunityChatMessage(opportunityId: string, message: string): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/opportunities/${opportunityId}/chat`, { message }));
  }
  markOpportunityChatRead(opportunityId: string): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/opportunities/${opportunityId}/chat/read`, {}));
  }

  // Shared multi-thread discussions between lead and opportunity
  getDiscussionStatus(entityType: 'lead' | 'opportunity', ids: string[]): Promise<Record<string, { entityId: string; discussionCount: number; messageCount: number; unreadCount: number; hasUnread: boolean; lastMessageAt: string | null }>> {
    if (!ids.length) return Promise.resolve({});
    const params = new HttpParams().set('ids', ids.join(','));
    return firstValueFrom(this.http.get<any>(`${API_BASE}/discussions/${entityType}/status`, { params }));
  }
  listDiscussions(entityType: 'lead' | 'opportunity', entityId: string): Promise<any[]> {
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/discussions/${entityType}/${entityId}`));
  }
  createDiscussion(entityType: 'lead' | 'opportunity', entityId: string, title: string, message?: string): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/discussions/${entityType}/${entityId}`, { title, message: message || '' }));
  }
  getDiscussionMessages(discussionId: string, markRead = true): Promise<any[]> {
    const params = new HttpParams().set('markRead', String(markRead));
    return firstValueFrom(this.http.get<any[]>(`${API_BASE}/discussions/threads/${discussionId}/messages`, { params }));
  }
  postDiscussionMessage(discussionId: string, message: string): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/discussions/threads/${discussionId}/messages`, { message }));
  }
  markDiscussionRead(discussionId: string): Promise<any> {
    return firstValueFrom(this.http.post<any>(`${API_BASE}/discussions/threads/${discussionId}/read`, {}));
  }
}
