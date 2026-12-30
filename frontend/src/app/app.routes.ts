import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';
import { ShellComponent } from './layout/shell.component';
import { LoginComponent } from './pages/login/login.component';
import { DashboardComponent } from './pages/dashboard/dashboard.component';
import { PipelineComponent } from './pages/pipeline/pipeline.component';
import { EntityListComponent } from './pages/entity-list/entity-list.component';
import { EntityFormComponent } from './pages/entity-form/entity-form.component';
import { ReportsComponent } from './pages/reports/reports.component';
import { SchemaDesignerComponent } from './pages/designers/schema-designer/schema-designer.component';
import { FormDesignerComponent } from './pages/designers/form-designer/form-designer.component';
import { WorkflowDesignerComponent } from './pages/designers/workflow-designer/workflow-designer.component';
import { ScreenDesignerComponent } from './pages/designers/screen-designer/screen-designer.component';
import { ReportDesignerComponent } from './pages/designers/report-designer/report-designer.component';
import { RbacAdminComponent } from './pages/admin/rbac-admin/rbac-admin.component';
import { UsersAdminComponent } from './pages/admin/users-admin/users-admin.component';
import { I18nAdminComponent } from './pages/admin/i18n-admin/i18n-admin.component';
import { DeploymentsComponent } from './pages/admin/deployments/deployments.component';
import { GroupsComponent } from './pages/groups/groups.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', component: DashboardComponent },
      { path: 'pipeline', component: PipelineComponent },
      { path: 'groups', component: GroupsComponent },
      { path: 'reports', component: ReportsComponent },
      { path: 'data/:entityName', component: EntityListComponent },
      { path: 'data/:entityName/:id', component: EntityFormComponent },
      { path: 'designers/schema', component: SchemaDesignerComponent },
      { path: 'designers/forms', component: FormDesignerComponent },
      { path: 'designers/workflows', component: WorkflowDesignerComponent },
      { path: 'designers/screens', component: ScreenDesignerComponent },
      { path: 'designers/reports', component: ReportDesignerComponent },
      { path: 'admin/users', component: UsersAdminComponent },
      { path: 'admin/rbac', component: RbacAdminComponent },
      { path: 'admin/i18n', component: I18nAdminComponent },
      { path: 'admin/deployments', component: DeploymentsComponent },
    ]
  },
  { path: '**', redirectTo: '' }
];
