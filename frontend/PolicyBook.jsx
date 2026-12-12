import React, { useEffect, useRef, useState } from 'react';
import { PagedText } from './Panels.jsx';

export default function PolicyBook({ guides, initial, loadVersions, close }) {
  const dialog = useRef(null);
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
    <div className="book-controls">
      <label>목차<select value={id} onChange={event => setEdition(guides.find(guide => guide.id === event.target.value))}>
        {guides.map((guide, chapter) => <option key={guide.id} value={guide.id}>{chapter + 1}. {guide.title}</option>)}
      </select></label>
      <label>게시 버전<select value={edition.version} onChange={event => setEdition(versions.get(Number(event.target.value)))}>
        {[...versions.keys()].sort((a, b) => b - a).map(version => <option key={version} value={version}>v{version}{version === latest ? ' · 최신' : ''}</option>)}
      </select></label>
    </div>
    {error && <p role="status">이전 버전을 불러오지 못했습니다. {error}</p>}
    <article className="book-page" aria-label="정책 본문">
      <h3>{edition.title}</h3>
      <PagedText key={id + ':' + edition.version} text={[
        edition.returnDays != null ? `일반 변심 모의 판정: 배송 완료일부터 ${edition.returnDays}일 이내 · 예외는 본문 확인` : '',
        edition.policy.replace(/^#{1,3} +/gm, ''),
        '프로그램 조작 방법', ...edition.steps.map((step, index) => `${index + 1}. ${step}`)
      ].filter(Boolean).join('\n\n')} />
      <label className="source-select">출처 원문<select value="" onChange={event => {
        if (event.target.value) window.open(event.target.value, '_blank', 'noopener,noreferrer');
      }}><option value="">확인할 출처 선택</option>
        {(edition.policy.match(/^https:\/\/\S+$/gm) || []).map((url, index) => <option key={url} value={url}>{index + 1}. {new URL(url).hostname}</option>)}
      </select></label>
    </article>
    <div className="book-footer">
      <button type="button" className="secondary" disabled={index <= 0}
        onClick={() => openChapter(index - 1)}>이전 장</button>
      <span>{index + 1} / {guides.length}</span>
      <button type="button" className="secondary" disabled={index >= guides.length - 1}
        onClick={() => openChapter(index + 1)}>다음 장</button>
    </div>
  </dialog>;
}
