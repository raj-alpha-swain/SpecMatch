import { TestBed } from '@angular/core/testing';
import { ToastService } from './toast.service';

describe('ToastService', () => {
  let service: ToastService;

  beforeEach(() => {
    vi.useFakeTimers();
    service = TestBed.inject(ToastService);
  });

  afterEach(() => vi.useRealTimers());

  it('shows a toast and removes it after its duration', () => {
    service.success('Saved');
    expect(service.toasts().length).toBe(1);

    vi.advanceTimersByTime(4000);
    expect(service.toasts().length).toBe(0);
  });

  it('collapses identical messages into one toast', () => {
    service.error('Cannot reach the server');
    service.error('Cannot reach the server');

    expect(service.toasts().length).toBe(1);
  });

  it('keeps at most four toasts on screen', () => {
    for (let i = 0; i < 6; i++) {
      service.info(`Message ${i}`);
    }
    expect(service.toasts().map((toast) => toast.message)).toEqual(['Message 2', 'Message 3', 'Message 4', 'Message 5']);
  });
});
