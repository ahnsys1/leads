export type SortDir = 'asc' | 'desc';

export interface TableSortState {
  column: string;
  dir: SortDir;
}

export type SortAccessor<T> = (item: T) => any;

export function toggleSort(current: TableSortState | null, column: string, defaultDir: SortDir = 'asc'): TableSortState {
  if (current && current.column === column) {
    return { column, dir: current.dir === 'asc' ? 'desc' : 'asc' };
  }
  return { column, dir: defaultDir };
}

export function sortIndicator(current: TableSortState | null, column: string): string {
  if (!current || current.column !== column) return '⇅';
  return current.dir === 'asc' ? '▲' : '▼';
}

export function sortRows<T>(
  items: T[] | null | undefined,
  state: TableSortState | null,
  accessors?: Record<string, SortAccessor<T>>
): T[] {
  if (!items || !items.length) return [];
  if (!state || !state.column) return items.slice();

  const col = state.column;
  const factor = state.dir === 'asc' ? 1 : -1;
  const accessor = accessors?.[col];

  return items.slice().sort((a, b) => {
    const va = accessor ? accessor(a) : (a as any)?.[col];
    const vb = accessor ? accessor(b) : (b as any)?.[col];
    return compareValues(va, vb, factor);
  });
}

function compareValues(a: any, b: any, factor: number): number {
  const aEmpty = a === null || a === undefined || a === '';
  const bEmpty = b === null || b === undefined || b === '';
  if (aEmpty && bEmpty) return 0;
  if (aEmpty) return 1;
  if (bEmpty) return -1;

  if (typeof a === 'boolean' && typeof b === 'boolean') {
    return ((a ? 1 : 0) - (b ? 1 : 0)) * factor;
  }

  if (typeof a === 'number' && typeof b === 'number') {
    return (a - b) * factor;
  }

  if (Array.isArray(a) || Array.isArray(b)) {
    const sa = Array.isArray(a) ? a.join(', ') : String(a);
    const sb = Array.isArray(b) ? b.join(', ') : String(b);
    return sa.localeCompare(sb, 'cs', { sensitivity: 'base', numeric: true }) * factor;
  }

  const sa = String(a);
  const sb = String(b);

  if (isIsoDateLike(sa) && isIsoDateLike(sb)) {
    const ta = Date.parse(sa);
    const tb = Date.parse(sb);
    if (!Number.isNaN(ta) && !Number.isNaN(tb)) {
      return (ta - tb) * factor;
    }
  }

  const na = Number(sa);
  const nb = Number(sb);
  if (Number.isFinite(na) && Number.isFinite(nb) && sa.trim() !== '' && sb.trim() !== '') {
    return (na - nb) * factor;
  }

  return sa.localeCompare(sb, 'cs', { sensitivity: 'base', numeric: true }) * factor;
}

function isIsoDateLike(value: string): boolean {
  return /^\d{4}-\d{2}-\d{2}/.test(value);
}
