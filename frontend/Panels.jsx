import React, { useLayoutEffect, useRef, useState } from 'react';

export function Pager({ page, count, onChange, label = '페이지' }) {
  const total = Math.max(1, count);
  return <div className="pager" aria-label={label + ' 이동'}>
    <button type="button" className="secondary" disabled={page <= 0} onClick={() => onChange(page - 1)}>이전</button>
    <span aria-live="polite">{label} {Math.min(page + 1, total)} / {total}</span>
    <button type="button" className="secondary" disabled={page >= total - 1} onClick={() => onChange(page + 1)}>다음</button>
  </div>;
}

export function PagedText({ text = '' }) {
  const viewport = useRef(null);
  const probe = useRef(null);
  const [pages, setPages] = useState(['']);
  const [page, setPage] = useState(0);
  useLayoutEffect(() => { setPage(0); }, [text]);
  useLayoutEffect(() => {
    function measure() {
      const height = viewport.current.clientHeight;
      if (!height || !viewport.current.clientWidth) return;
      const output = [];
      let offset = 0;
      while (offset < text.length) {
        let lo = 1, hi = text.length - offset, fit = 1;
        while (lo <= hi) {
          const mid = Math.floor((lo + hi) / 2);
          probe.current.textContent = text.slice(offset, offset + mid);
          if (probe.current.scrollHeight <= height - 2) { fit = mid; lo = mid + 1; }
          else hi = mid - 1;
        }
        // Prefer a paragraph boundary; preserve all characters, including whitespace.
        if (offset + fit < text.length) {
          const newline = text.lastIndexOf('\n', offset + fit - 1);
          if (newline > offset + fit / 2) fit = newline - offset + 1;
        }
        output.push(text.slice(offset, offset + fit));
        offset += fit;
      }
      probe.current.textContent = '';
      setPages(output.length ? output : ['']);
    }
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(viewport.current);
    return () => observer.disconnect();
  }, [text]);
  const current = Math.min(page, pages.length - 1);
  return <div className="paged-text">
    <div className="text-viewport" ref={viewport}>
      <div className="page-copy">{pages[current]}</div>
      <div className="page-copy measure-copy" ref={probe} aria-hidden="true" />
    </div>
    <Pager page={current} count={pages.length} onChange={setPage} />
  </div>;
}
