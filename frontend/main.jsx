import React, { useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import PolicyBook from './PolicyBook.jsx';
import { Pager, PagedText } from './Panels.jsx';

const samples = [
  ['ORD-1024', '어제 주문했는데 결제를 취소해 주세요.', '결제 취소'],
  ['ORD-1025', '상품을 받았는데 변심으로 반품하고 싶어요.', '반품 · 5일'],
  ['ORD-1027', '받은 지 열흘 된 상품을 변심으로 반품하고 싶어요.', '반품 · 10일'],
  ['ORD-1028', '받은 상품을 변심으로 반품하고 싶어요.', '반품 · 완료일 누락'],
  ['ORD-1026', '환불이 언제 되는지 진행 상태를 알려 주세요.', '환불 조회'],
];
const won = new Intl.NumberFormat('ko-KR', { style: 'currency', currency: 'KRW' });

async function api(path, method = 'GET', data, signal) {
  const response = await fetch('/api' + path, {
    method,
    signal,
    ...(data && { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) }),
  });
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.detail || '요청을 처리하지 못했습니다 (' + response.status + ').');
  }
  return response.json();
}

function loadPolicyVersions(id, signal) {
  return api('/guides/' + encodeURIComponent(id) + '/versions', 'GET', undefined, signal);
}

function PolicyEditor({ guides, publish, preview, openBook }) {
  const [id, setId] = useState('');
  const [body, setBody] = useState('');
  const [days, setDays] = useState(7);
  const [impact, setImpact] = useState(null);
  const [tab, setTab] = useState('edit');
  const [casePage, setCasePage] = useState(0);
  const guide = guides.find(item => item.id === id);
  const comparison = impact?.beforeVersion === guide?.version ? impact : null;
  function selectGuide(nextId) {
    const next = guides.find(item => item.id === nextId);
    setId(nextId); setBody(next?.policy || ''); setDays(next?.returnDays || 7);
    setImpact(null); setTab('edit');
  }
  return <section className="panel">
    <div className="document"><h2>정책 관리</h2>
      <button type="button" className="secondary" disabled={!guides.length}
        onClick={() => openBook(guide || guides[0])}>정책서 읽기</button></div>
    <label>수정할 문서<select value={id} onChange={event => selectGuide(event.target.value)}>
      <option value="">문서 선택</option>
      {guides.map(item => <option key={item.id} value={item.id}>{item.title} · v{item.version}</option>)}
    </select></label>
    {guide && <>
      <div className="tabs"><button type="button" aria-pressed={tab === 'edit'} onClick={() => setTab('edit')}>본문 편집</button>
        <button type="button" disabled={!comparison} aria-pressed={tab === 'impact'} onClick={() => setTab('impact')}>변경 영향</button></div>
      <form className="panel-form" hidden={tab !== 'edit'} onSubmit={event => {
        event.preventDefault();
        const edit = { version: guide.version, policy: body, ...(guide.returnDays != null && { returnDays: Number(days) }) };
        if (event.nativeEvent.submitter?.value === 'preview') {
          preview(edit, value => { setImpact(value); setCasePage(0); setTab('impact'); });
        } else publish(guide.id, edit);
      }}>
        <label className="editor-label">정책 본문<textarea required maxLength={20000} value={body}
          onChange={event => { setBody(event.target.value); setImpact(null); }} /></label>
        {guide.returnDays != null && <label className="inline-label">변심 반품 기한 (일)
          <input type="number" min="1" max="90" required value={days}
            onChange={event => { setDays(event.target.value); setImpact(null); }} /></label>}
        <div className="actions">
          {guide.returnDays != null && <button className="secondary" value="preview">변경 영향 미리보기</button>}
          <button disabled={guide.returnDays != null && !comparison}>새 버전 게시</button>
        </div>
      </form>
      {tab === 'impact' && comparison && <>
        <p>v{comparison.beforeVersion} ({comparison.beforeDays}일) → v{comparison.afterVersion} ({comparison.afterDays}일) ·
          판단 변경 {comparison.cases.filter(item => item.changed).length}/{comparison.cases.length}건</p>
        <PagedText key={casePage} text={(() => {
          const item = comparison.cases[casePage];
          return item ? `${item.label}\n배송 완료일: ${item.deliveredOn || '미확인'} · 판단일: ${item.assessedOn}\n\n현재: ${item.before.label}\n${item.before.draft}\n\n변경 후: ${item.after.label}\n${item.after.draft}` : '비교 사례가 없습니다.';
        })()} />
        <Pager page={casePage} count={comparison.cases.length} onChange={setCasePage} label="검토 사례" />
      </>}
    </>}
    {!guide && <p className="muted">문서를 선택하면 본문 편집과 변경 영향 검토를 진행할 수 있습니다.</p>}
  </section>;
}

function Desk() {
  const [menu, setMenu] = useState('inquiry');
  const [listPage, setListPage] = useState(0);
  const [answerTab, setAnswerTab] = useState('draft');
  const [orderTab, setOrderTab] = useState('summary');
  const [data, setData] = useState({ orders: [], guides: [], events: [] });
  const [inbox, setInbox] = useState([]);
  const [orderId, setOrderId] = useState('');
  const [text, setText] = useState('');
  const [result, setResult] = useState(null);
  const [draft, setDraft] = useState('');
  const [comparisonDraft, setComparisonDraft] = useState(null);
  const [details, setDetails] = useState(null);
  const [bookChapter, setBookChapter] = useState(null);
  const [guideId, setGuideId] = useState('');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');

  async function reload() {
    const [orders, guides, events] = await Promise.all([api('/orders'), api('/guides'), api('/events')]);
    setData({ orders, guides, events });
    setOrderId(previous => previous || orders[0]?.id || '');
  }

  async function refreshInbox() {
    setInbox(await api('/inquiries'));
  }

  useEffect(() => {
    Promise.all([reload(), refreshInbox()]).catch(failure => setError(failure.message));
    const timer = window.setInterval(() => {
      api('/guides').then(guides => setData(current => ({
        ...current,
        guides: guides.map(guide => {
          const previous = current.guides.find(item => item.id === guide.id);
          return previous?.version > guide.version ? previous : guide;
        }),
      }))).catch(() => {});
    }, 10000);
    return () => window.clearInterval(timer);
  }, []);

  function clearReview() {
    setResult(null);
    setDraft('');
    setComparisonDraft(null);
    setGuideId('');
  }

  async function run(action) {
    setBusy(true);
    setNotice('');
    setError('');
    try {
      await action();
    } catch (failure) {
      setError(failure.message);
    } finally {
      setBusy(false);
    }
  }

  function analyze(id, message, receive = false) {
    clearReview();
    return run(async () => {
      const response = await api(receive ? '/inquiries' : '/recommend', 'POST', { orderId: id, text: message });
      const review = receive ? response.review : response;
      if (receive) setInbox(current => [response, ...current]);
      await reload();
      setResult(review);
      setDraft(review.draft);
      setGuideId(review.guide?.id || '');
      setAnswerTab('draft');
      setMenu('answer');
    });
  }

  const order = data.orders.find(item => item.id === orderId);
  const orderVersion = order?.version;
  useEffect(() => {
    if (!orderId || orderVersion == null) return;
    let cancelled = false;
    setDetails(null);
    api('/orders/' + encodeURIComponent(orderId)).then(value => {
      if (!cancelled) setDetails({ id: orderId, version: orderVersion, value });
    }).catch(error => {
      if (!cancelled) setDetails({ id: orderId, version: orderVersion, error: error.message });
    });
    return () => { cancelled = true; };
  }, [orderId, orderVersion]);
  const selection = details?.id === orderId && details.version === orderVersion ? details : null;
  const detail = selection?.value;
  const manualGuide = data.guides.find(item => item.id === guideId);
  const evidence = result?.evidence || [];
  const selected = evidence.find(item => item.guide.id === guideId);
  const guide = selected?.guide || manualGuide;
  function isStale(review) {
    return review?.evidence?.some(({ guide }) =>
      data.guides.find(item => item.id === guide.id)?.version > guide.version);
  }
  const stale = isStale(result);

  function refreshReview() {
    return run(async () => {
      const review = await api('/recommend', 'POST', { orderId, text });
      await reload();
      setComparisonDraft(review);
      setAnswerTab('latest');
    });
  }

  function perform(action, label) {
    const policy = data.guides.find(item => item.id === action);
    const reviewedPolicy = result?.guide?.id === action ? result.guide : policy;
    if (action !== 'ship' && !window.confirm(order.id + ' 주문의 ' + label + '을 진행할까요?')) return;
    run(async () => {
      try {
        await api('/orders/' + order.id + '/' + action, 'POST', {
          version: order.version, policyVersion: reviewedPolicy?.version || 0,
        });
        setNotice(label + ' 처리 완료');
        clearReview();
      } finally {
        await reload();
      }
    });
  }

  const menus = [['inquiry', '고객 문의'], ['answer', '답변 작성'], ['grounds', '근거·가이드'],
    ['order', '주문 처리'], ['inbox', '접수 목록'], ['policies', '정책 관리']];
  const ticket = inbox[Math.min(listPage, Math.max(0, inbox.length - 1))];
  const orderEvents = data.events.filter(event => event.orderId === orderId);
  return <div className="app-frame">
    <header><h1>커머스 상담 데스크</h1><span className="brand">고객 운영</span></header>
    <div className="app-layout">
      <nav className="main-nav" aria-label="업무 메뉴">
        {menus.map(([id, label]) => <button key={id} disabled={busy} aria-current={menu === id ? 'page' : undefined}
          onClick={() => setMenu(id)}>{label}{id === 'inbox' && ` (${inbox.length})`}</button>)}
      </nav>
      <main>
        <div className="feedback" aria-live="polite">
          <span role={error ? 'alert' : 'status'} title={error || notice}>{busy ? '처리 중입니다…' : error || notice || '메뉴를 선택해 상담 업무를 진행하세요.'}</span>
        </div>
        <fieldset className="work-area" disabled={busy}>
          <section className="panel" hidden={menu !== 'inquiry'}>
            <h2>고객 문의</h2>
            <div className="toolbar">
              <label>주문 목록<select value={orderId} onChange={event => { setOrderId(event.target.value); clearReview(); }}>
                {data.orders.map(item => <option key={item.id} value={item.id}>{item.id} · {item.customer}</option>)}
              </select></label>
              <label>예시 문의<select defaultValue="" onChange={event => {
                if (event.target.value === '') return;
                const [id, message] = samples[Number(event.target.value)];
                setOrderId(id); setText(message); clearReview(); event.target.value = '';
              }}><option value="">예시 선택</option>{samples.map((sample, index) => <option key={sample[0]} value={index}>{sample[2]}</option>)}</select></label>
            </div>
            <form className="panel-form" onSubmit={event => { event.preventDefault(); analyze(orderId, text, true); }}>
              <label className="editor-label">고객 메시지<textarea required maxLength={2000} value={text}
                onChange={event => { setText(event.target.value); clearReview(); }} placeholder="고객 문의를 입력하거나 AI로 만들어 보세요." /></label>
              <div className="actions">
                <button type="button" className="secondary" disabled={!orderId} onClick={() => run(async () => {
                  const generated = await api('/inquiries/generate', 'POST', { orderId });
                  setText(generated.text); clearReview();
                  setNotice(generated.source + ' · 가상 문의를 확인한 뒤 접수하세요.');
                })}>AI 고객 문의 만들기</button>
                <button disabled={!orderId || !text.trim()}>문의 접수 및 분석</button>
              </div>
            </form>
          </section>
          <section className="panel" hidden={menu !== 'answer'}>
            <div className="document"><h2>답변 작성</h2><span className="status">{orderId || '주문 미선택'} · {result?.source || '분석 전'}</span></div>
            <div className="tabs">
              {['draft', 'plan', 'message', ...(comparisonDraft ? ['latest'] : [])].map(tab => <button key={tab} aria-pressed={answerTab === tab}
                onClick={() => setAnswerTab(tab)}>{({ draft: '답변 초안', plan: '대응 방안', message: '고객 원문', latest: '새 초안 비교' })[tab]}</button>)}
            </div>
            {stale && <div className="document warning"><span>정책이 갱신되었습니다. 새 초안을 확인하세요.</span>
              <button onClick={refreshReview}>최신 정책 확인</button></div>}
            {answerTab === 'draft' && <>
              {result?.decision && <p className="status">{result.decision.label} · {result.decision.reason}</p>}
              <label className="editor-label">고객 답변 초안<textarea value={draft} onChange={event => setDraft(event.target.value)}
                placeholder="고객 문의를 분석하면 답변 초안이 표시됩니다." /></label>
              <div className="actions"><button disabled={stale || !draft} onClick={() => run(async () => {
                await navigator.clipboard.writeText(draft); setNotice('답변을 복사했습니다.');
              })}>답변 복사</button><button className="secondary" onClick={() => setMenu('grounds')}>근거 확인 ({evidence.length})</button>
                <button className="secondary" onClick={() => setMenu('order')}>주문 처리</button></div>
            </>}
            {answerTab === 'plan' && <PagedText text={result?.plan || '추천 대응 방안이 없습니다. 근거·가이드에서 정책과 조작 방법을 확인하세요.'} />}
            {answerTab === 'message' && <PagedText text={text || '접수한 고객 메시지가 없습니다.'} />}
            {answerTab === 'latest' && comparisonDraft && <>
              <PagedText text={`현재 초안\n${draft}\n\n새 초안 · v${comparisonDraft.guide?.version || '-'}\n${comparisonDraft.draft || '새 초안을 찾지 못했습니다.'}`} />
              <button disabled={!comparisonDraft.draft || isStale(comparisonDraft)} onClick={() => {
                setDraft(comparisonDraft.draft); setResult(comparisonDraft); setGuideId(comparisonDraft.guide?.id || '');
                setComparisonDraft(null); setAnswerTab('draft');
              }}>새 초안 적용</button>
            </>}
          </section>
          <section className="panel" hidden={menu !== 'grounds'}>
            <h2>추천 근거 {evidence.length}건</h2>
            {evidence.length > 0 && <div className="tabs" aria-label="추천 정책">
              {evidence.map(({ guide: doc }, i) => <button key={doc.id} aria-pressed={guideId === doc.id}
                onClick={() => setGuideId(doc.id)}>{i + 1}. {doc.title} · v{doc.version}</button>)}
            </div>}
            <label>참고 문서<select value={guideId} onChange={event => setGuideId(event.target.value)}>
              <option value="">문서 선택</option>{data.guides.map(item => <option key={item.id} value={item.id}>{item.title}</option>)}
            </select></label>
            <PagedText key={guideId} text={[
              selected ? `${selected === evidence[0] ? '주요 근거' : '추가 근거'} · ${selected.source || '직접 일치하는 문장 없음'}` : '참고할 정책을 선택해 조작 방법을 확인하세요.',
              ...(selected?.excerpts || []).map(item => `${item.heading || '발췌'}\n${item.text}`),
              guide ? `${guide.title} · v${guide.version}\n프로그램 조작 방법\n${guide.steps.map((step, i) => `${i + 1}. ${step}`).join('\n\n')}` : ''
            ].join('\n\n')} />
            <div className="actions"><button disabled={!guide} onClick={() => setBookChapter(guide)}>선택 정책서 읽기</button>
              <button className="secondary" onClick={() => setMenu('answer')}>답변 작성으로</button></div>
          </section>
          <section className="panel" hidden={menu !== 'order'}>
            <div className="document"><h2>주문 처리</h2><span className="status">{order?.status || '주문 미선택'}</span></div>
            <label>주문<select value={orderId} onChange={event => { setOrderId(event.target.value); clearReview(); }}>
              {data.orders.map(item => <option key={item.id} value={item.id}>{item.id} · {item.customer}</option>)}
            </select></label>
            <div className="tabs"><button aria-pressed={orderTab === 'summary'} onClick={() => setOrderTab('summary')}>상품·결제</button>
              <button aria-pressed={orderTab === 'events'} onClick={() => setOrderTab('events')}>처리 이력 ({orderEvents.length})</button></div>
            <PagedText text={orderTab === 'events' ? (orderEvents.map(event => `${event.description} · ${new Date(event.time).toLocaleString('ko-KR')}`).join('\n\n') || '아직 처리 기록이 없습니다.')
              : selection?.error || (detail ? [
                `주문: ${order.id} · ${order.customer}\n배송 완료일: ${order.deliveredOn || '미확인'}`,
                '주문 상품\n' + detail.items.map(item => `${item.productName} · ${won.format(item.unitPriceWon)} × ${item.quantity}`).join('\n'),
                detail.payment ? `결제: ${detail.payment.id} · ${won.format(detail.payment.amountWon)} · ${detail.payment.status === 'CANCELLED' ? '결제 취소 완료' : '결제 완료'}` : '등록된 결제가 없습니다.',
                detail.returnRequest ? `반품 접수 정책 v${detail.returnRequest.policyVersion}` : ''
              ].join('\n\n') : '주문 정보를 확인 중입니다.')} />
            <div className="actions">
              <button disabled={order?.status !== '결제 완료'} onClick={() => perform('cancel', '결제 취소')}>결제 취소</button>
              <button disabled={order?.status !== '배송 완료' || stale || (result?.decision && result.decision.outcome !== 'ELIGIBLE')}
                onClick={() => perform('return', '변심 반품 접수')}>변심 반품 접수</button>
              <button className="secondary" disabled={order?.status !== '결제 완료'} onClick={() => perform('ship', '모의 출고')}>모의 출고</button>
            </div>
          </section>
          <section className="panel" hidden={menu !== 'inbox'}>
            <div className="document"><h2>접수 목록 · {inbox.length}건</h2><button className="secondary" onClick={() => run(refreshInbox)}>새로고침</button></div>
            <label>접수된 문의<select value={ticket?.id || ''} onChange={event => setListPage(inbox.findIndex(item => item.id === event.target.value))}>
              {!inbox.length && <option value="">접수된 문의 없음</option>}
              {inbox.map((item, index) => <option key={item.id} value={item.id}>{index + 1}. {item.inquiry.orderId} · {item.inquiry.text.slice(0, 35)}</option>)}
            </select></label>
            <PagedText text={ticket?.inquiry.text || '접수된 문의가 없습니다.'} />
            <Pager page={Math.min(listPage, Math.max(0, inbox.length - 1))} count={inbox.length} onChange={setListPage} label="문의" />
            <button disabled={!ticket} onClick={() => {
              const { orderId: id, text: message } = ticket.inquiry;
              setOrderId(id); setText(message); analyze(id, message);
            }}>이 문의로 상담 계속하기</button>
          </section>
          <div className="policy-container" hidden={menu !== 'policies'}>
            <PolicyEditor guides={data.guides} openBook={setBookChapter}
              preview={(edit, show) => run(async () => show(await api('/guides/return/impact', 'POST', edit)))}
              publish={(id, edit) => run(async () => {
                try { const published = await api('/guides/' + id, 'PUT', edit); setNotice(published.title + ' v' + published.version + ' 게시 완료'); }
                finally { await reload(); }
              })} />
          </div>
        </fieldset>
      </main>
    </div>
    {bookChapter && <PolicyBook initial={bookChapter} guides={data.guides} loadVersions={loadPolicyVersions} close={() => setBookChapter(null)} />}
  </div>;
}

createRoot(document.getElementById('root')).render(<Desk />);
