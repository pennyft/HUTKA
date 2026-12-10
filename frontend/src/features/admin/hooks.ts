import { keepPreviousData, useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useSearchParams } from 'react-router'
import { ApiError, errorMessage } from '@/api/errors'
import { toast } from '@/shared/ui/toast'
import { ADMIN_PAGE_SIZE, adminApi, type UsersQuery } from './api'
import { pageCount } from './logic'
import { useAdminStore } from './store'
import type { AdminUserDetail, DashboardAttentionKind } from './types'

/** Запросы админки идут только при живой сессии: до проверки /admin/auth/me и после выхода они не нужны. */
const useAuthed = () => useAdminStore((s) => s.status === 'authed')

export function useDashboard(days: number) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'dashboard', days], queryFn: ({ signal }) => adminApi.dashboard(days, signal), enabled: authed, staleTime: 30_000, refetchInterval: 60_000 })
}

export function useDashboardAttention(kind: DashboardAttentionKind, page: number) {
  const authed = useAuthed()
  return useQuery({
    queryKey: ['admin', 'dashboard', 'attention', kind, page],
    queryFn: ({ signal }) => adminApi.dashboardAttention(kind, page, signal),
    enabled: authed,
    staleTime: 30_000,
    refetchInterval: 60_000,
  })
}

/** Список пользователей. Пока грузится следующая страница или меняется фильтр, показываем прежний результат: таблица не мигает. */
export function useAdminUsers(q: UsersQuery) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'users', q], queryFn: ({ signal }) => adminApi.users(q, signal), enabled: authed, placeholderData: keepPreviousData })
}

export function useAdminUser(id: string) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'user', id], queryFn: ({ signal }) => adminApi.user(id, signal), enabled: authed && !!id })
}

/** Все оценки пользователя (в профиле только последние) подгружаются порциями. */
export function useUserRatings(id: string, enabled: boolean) {
  return useInfiniteQuery({
    queryKey: ['admin', 'user-ratings', id],
    enabled,
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) => adminApi.userRatings(id, pageParam, signal),
    getNextPageParam: (last, all) => (all.reduce((n, p) => n + p.items.length, 0) < last.total ? all.length : undefined),
  })
}

export function useLicenseRequests(page: number) {
  const authed = useAuthed()
  return useQuery({ queryKey: ['admin', 'license-requests', page], queryFn: ({ signal }) => adminApi.licenseRequests(page, signal), enabled: authed, placeholderData: keepPreviousData })
}

/** После удаления последней строки возвращает на последнюю доступную страницу с прежними фильтрами. */
export function useAdminPageCorrection(page: number, total: number | undefined, isPlaceholderData: boolean) {
  const [params, setParams] = useSearchParams()
  useEffect(() => {
    if (total === undefined || isPlaceholderData) return
    const last = pageCount(total, ADMIN_PAGE_SIZE) - 1
    if (page <= last) return
    const next = new URLSearchParams(params)
    if (last === 0) next.delete('page')
    else next.set('page', String(last + 1))
    setParams(next, { replace: true })
  }, [page, total, isPlaceholderData, params, setParams])
}

/** После любого действия по пользователю обновляем списки, профиль и счётчики очередей в меню. 409 (уже обработано) показываем текстом бэка. */
function useRefreshAfter() {
  const qc = useQueryClient()
  return (id: string) => {
    void qc.invalidateQueries({ queryKey: ['admin', 'user', id] })
    void qc.invalidateQueries({ queryKey: ['admin', 'users'] })
    void qc.invalidateQueries({ queryKey: ['admin', 'license-requests'] })
    void qc.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
    void qc.invalidateQueries({ queryKey: ['nav', 'admin-queues'] })
  }
}

export function useUserActions() {
  const qc = useQueryClient()
  const updated = (user: AdminUserDetail, message: string) => {
    qc.setQueryData(['admin', 'user', user.id], user)
    void qc.invalidateQueries({ queryKey: ['admin', 'users'] })
    void qc.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
    toast.success(message)
  }
  const failed = (error: unknown, id: string) => {
    if (error instanceof ApiError && error.status === 409) void qc.invalidateQueries({ queryKey: ['admin', 'user', id] })
    toast.error(errorMessage(error))
  }
  const block = useMutation({
    mutationFn: (v: { id: string; reason: string }) => adminApi.block(v.id, v.reason),
    onSuccess: (user) => updated(user, 'Пользователь заблокирован.'),
    onError: (error, { id }) => failed(error, id),
  })
  const unblock = useMutation({
    mutationFn: (id: string) => adminApi.unblock(id),
    onSuccess: (user) => updated(user, 'Пользователь разблокирован.'),
    onError: failed,
  })
  return { block, unblock }
}

export function useLicenseActions() {
  const refresh = useRefreshAfter()
  const approve = useMutation({
    mutationFn: (id: string) => adminApi.approveLicense(id),
    onSuccess: () => toast.success('Удостоверение подтверждено.'),
    onError: (e) => toast.error(errorMessage(e)),
    onSettled: (_data, _error, id) => refresh(id),
  })
  const reject = useMutation({
    mutationFn: (v: { id: string; reason: string }) => adminApi.rejectLicense(v.id, v.reason),
    onSuccess: () => toast.success('Заявка отклонена, пользователь получит причину.'),
    onError: (e) => toast.error(errorMessage(e)),
    onSettled: (_data, _error, { id }) => refresh(id),
  })
  return { approve, reject }
}
