import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api } from '../api/client';
import { useToast } from './ToastContext';

interface QueuedAction {
  id: string;
  method: 'PATCH' | 'POST';
  url: string;
  payload: unknown;
  description: string;
  createdAt: string;
}

interface OfflineContextValue {
  online: boolean;
  pendingCount: number;
  enqueueOrExecute: (action: Omit<QueuedAction, 'id' | 'createdAt'>) => Promise<boolean>;
  flushQueue: () => Promise<void>;
}

const STORAGE_KEY = 'taskorbit_offline_queue_v1';
const OfflineQueueContext = createContext<OfflineContextValue | null>(null);

export const OfflineQueueProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [online, setOnline] = useState(typeof navigator !== 'undefined' ? navigator.onLine : true);
  const [queue, setQueue] = useState<QueuedAction[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      return raw ? (JSON.parse(raw) as QueuedAction[]) : [];
    } catch {
      return [];
    }
  });
  const toast = useToast();

  const saveQueue = (items: QueuedAction[]) => {
    setQueue(items);
    localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
  };

  const flushQueue = useCallback(async () => {
    if (!navigator.onLine || queue.length === 0) return;
    const remaining: QueuedAction[] = [];
    let synced = 0;
    for (const item of queue) {
      try {
        if (item.method === 'PATCH') {
          await api.patch(item.url, item.payload);
        } else {
          await api.post(item.url, item.payload);
        }
        synced++;
      } catch {
        remaining.push(item);
      }
    }
    saveQueue(remaining);
    if (synced > 0) {
      toast.success(`Synced ${synced} offline update${synced > 1 ? 's' : ''}.`);
    }
  }, [queue, toast]);

  useEffect(() => {
    const onOnline = () => {
      setOnline(true);
      flushQueue();
    };
    const onOffline = () => setOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, [flushQueue]);

  const enqueueOrExecute = useCallback(
    async (action: Omit<QueuedAction, 'id' | 'createdAt'>): Promise<boolean> => {
      if (!navigator.onLine) {
        const queued: QueuedAction = {
          ...action,
          id: Math.random().toString(36).slice(2),
          createdAt: new Date().toISOString(),
        };
        saveQueue([...queue, queued]);
        toast.info(`Offline: queued "${action.description}" for automatic sync.`);
        return false;
      }
      if (action.method === 'PATCH') {
        await api.patch(action.url, action.payload);
      } else {
        await api.post(action.url, action.payload);
      }
      return true;
    },
    [queue, toast]
  );

  return (
    <OfflineQueueContext.Provider value={{ online, pendingCount: queue.length, enqueueOrExecute, flushQueue }}>
      {children}
    </OfflineQueueContext.Provider>
  );
};

export function useOfflineQueue() {
  const ctx = useContext(OfflineQueueContext);
  if (!ctx) throw new Error('useOfflineQueue must be used within OfflineQueueProvider');
  return ctx;
}
