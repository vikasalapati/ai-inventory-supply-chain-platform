import { Component, type ErrorInfo, type ReactNode } from 'react';
import { AlertTriangle } from 'lucide-react';
import { Button } from './Button';

interface State {
  hasError: boolean;
  message: string;
}

/**
 * Catches unexpected runtime rendering errors so one broken widget never turns
 * the whole application into a blank white screen.
 */
export class ErrorBoundary extends Component<{ children: ReactNode }, State> {
  state: State = { hasError: false, message: '' };

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, message: error.message };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Unhandled UI error:', error, info.componentStack);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
          <div className="max-w-md rounded-2xl border border-slate-200 bg-white p-6 text-center shadow-sm">
            <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-rose-100 text-rose-600">
              <AlertTriangle className="h-6 w-6" />
            </div>
            <h1 className="text-lg font-semibold text-slate-900">Unexpected UI error</h1>
            <p className="mt-1 text-sm text-slate-600">{this.state.message || 'Please reload the page.'}</p>
            <Button className="mt-5" onClick={() => window.location.reload()}>
              Reload application
            </Button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
