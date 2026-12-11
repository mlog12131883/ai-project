import React, { useEffect, useRef, useState } from 'react';

function PolicyText({ text }) {
  return text.trim().split(/\r?\n[ \t]*\r?\n/).map((paragraph, index) => {
    const lines = paragraph.trim().split(/\r?\n/);
    const heading = lines[0].match(/^#{1,3}\s+(.+)$/);
    if (!heading) return <p key={index}>{paragraph}</p>;
    return <div key={index}>
      <h4>{heading[1]}</h4>
      {lines.length > 1 && <p>{lines.slice(1).join('\n')}</p>}
    </div>;
  });
}

export default function PolicyBook({ guides, initial, loadVersions, close }) {
  const dialog = useRef(null);
  const page = useRef(null);
  const [edition, setEdition] = useState(initial || guides[0]);
  const [history, setHistory] = useState(null);
  const [error, setError] = useState('');
  const id = edition.id;
  const index = guides.findIndex(guide => guide.id === id);
  const current = guides[index];

  useEffect(() => {
    dialog.current.showModal();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setHistory(null);
    setError('');
    loadVersions(id, controller.signal).then(items => {
      if (!controller.signal.aborted) setHistory({ id, items });
    }).catch(error => {
      if (!controller.signal.aborted) setError(error.message);
    });
    return () => controller.abort();
  }, [id, loadVersions]);

  useEffect(() => {
    page.current.scrollTop = 0;
  }, [id, edition.version]);

  const versions = new Map([edition, current, ...(history?.id === id ? history.items : [])]
    .filter(Boolean).map(document => [document.version, document]));
  const latest = Math.max(...versions.keys());

  function openChapter(chapter) {
    setEdition(guides[chapter]);
  }

  return <dialog className="policy-book" ref={dialog} aria-labelledby="policy-book-title" onClose={close}>
    <div className="book-header">
      <h2 id="policy-book-title">상담 정책서</h2>
      <button type="button" className="secondary" onClick={() => dialog.current.close()}>닫기</button>
    </div>
    <div className="book-layout">
      <nav className="book-contents" aria-label="정책서 목차">
        <h3>목차</h3>
        <ol>{guides.map((guide, chapter) => <li key={guide.id}>
          <button type="button" aria-current={id === guide.id ? 'page' : undefined}
            onClick={() => openChapter(chapter)}>{guide.title}</button>
        </li>)}</ol>
      </nav>
      <article className="book-page" ref={page} aria-label="정책 본문">
        <div className="book-version">
          <span>{index + 1}장</span>
          <label>게시 버전<select value={edition.version}
            onChange={event => setEdition(versions.get(Number(event.target.value)))}>
            {[...versions.keys()].sort((a, b) => b - a).map(version =>
              <option key={version} value={version}>v{version}{version === latest ? ' · 최신' : ''}</option>)}
          </select></label>
        </div>
        {error && <p role="status">이전 버전을 불러오지 못했습니다. {error}</p>}
        <h3>{edition.title}</h3>
        <div className="book-body">
          {edition.returnDays != null && <p className="book-rule">
            배송 완료일부터 <strong>{edition.returnDays}일</strong> 이내 · 마지막 날 포함
          </p>}
          <PolicyText text={edition.policy} />
          <h4>프로그램 조작 방법</h4>
          <ol>{edition.steps.map(step => <li key={step}>{step}</li>)}</ol>
        </div>
      </article>
    </div>
    <div className="book-footer">
      <button type="button" className="secondary" disabled={index <= 0}
        onClick={() => openChapter(index - 1)}>이전 장</button>
      <span>{index + 1} / {guides.length}</span>
      <button type="button" className="secondary" disabled={index >= guides.length - 1}
        onClick={() => openChapter(index + 1)}>다음 장</button>
    </div>
  </dialog>;
}
