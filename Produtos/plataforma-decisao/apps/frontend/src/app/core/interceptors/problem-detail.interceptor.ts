import { HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ProblemDetailError, normalizeHttpError } from '../models/problem-detail.model';

export const problemDetailInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((error: unknown) => throwError(() => new ProblemDetailError(normalizeHttpError(error))))
  );
