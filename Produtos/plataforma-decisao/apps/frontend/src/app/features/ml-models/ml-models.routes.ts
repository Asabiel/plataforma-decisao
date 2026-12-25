import { Routes } from '@angular/router';
import { MlModelDetailPage } from './ml-model-detail.page';
import { MlModelsListPage } from './ml-models-list.page';

export const ML_MODELS_ROUTES: Routes = [
  { path: '', component: MlModelsListPage },
  { path: ':modelKey', component: MlModelDetailPage },
];
