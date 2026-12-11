import React, { useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import PolicyBook from './PolicyBook.jsx';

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
  const [impact, setImpact] = useState(null);
  const [opened, setOpened] = useState(null);
  const guide = guides.find(item => item.id === id);
  const comparison = impact?.beforeVersion === guide?.version ? impact : null;
  return <section>
    <div className="document">
      <h2>정책 문서 관리</h2>
      <button type="button" className="secondary" disabled={!guides.length}
        onClick={() => openBook(guide || guides[0])}>정책서 열기</button>
    </div>
    <label>수정할 문서
      <select value={id} onChange={event => {
        setId(event.target.value);
        setImpact(null);
        setOpened(null);
      }}>
        <option value="">문서 선택</option>
        {guides.map(item => <option key={item.id} value={item.id}>{item.title} · v{item.version}</option>)}
      </select>
    </label>
    {guide && <form key={guide.id + guide.version} onChange={() => {
      setImpact(null);
      setOpened(null);
    }} onSubmit={event => {
      event.preventDefault();
      const fields = new FormData(event.currentTarget);
      const edit = { version: guide.version, policy: fields.get('policy') };
      if (guide.returnDays != null) edit.returnDays = Number(fields.get('returnDays'));
      if (event.nativeEvent.submitter?.value === 'preview') {
        preview(edit, setImpact);
      } else {
        publish(guide.id, edit);
      }
    }}>
      <label>정책 본문<textarea name="policy" rows="7" required maxLength={20000} defaultValue={guide.policy} />
        <small className="muted">빈 줄로 문단을 나누고, 줄 앞에 ##를 붙여 소제목을 넣을 수 있습니다.</small>
      </label>
      {guide.returnDays != null && <label>배송 완료일부터 변심 반품 가능 기간 (일)
        <input name="returnDays" type="number" min="1" max="90" required defaultValue={guide.returnDays} />
      </label>}
      <div className="samples">
        {guide.returnDays != null && <button className="secondary" value="preview">변경 영향 미리보기</button>}
        <button disabled={guide.returnDays != null && !comparison}>새 버전 게시</button>
      </div>
    </form>}
    {comparison && <>
      <h3>반품 정책 변경 영향</h3>
      <p>v{comparison.beforeVersion} ({comparison.beforeDays}일) → v{comparison.afterVersion} ({comparison.afterDays}일) ·
        처리 판단 변경 {comparison.cases.filter(item => item.changed).length}/{comparison.cases.length}건</p>
      <div className="table-scroll"><table>
        <thead><tr><th scope="col">검토 사례</th><th scope="col">현재</th><th scope="col">게시 예정</th></tr></thead>
        <tbody>{comparison.cases.map((item, index) => <tr key={index} className={item.changed ? 'changed' : ''}>
          <th scope="row"><button className="secondary" aria-expanded={opened === index}
            onClick={() => setOpened(opened === index ? null : index)}>{item.label}</button></th>
          <td>{item.before.label}</td><td>{item.after.label}</td>
        </tr>)}</tbody>
      </table></div>
      {opened != null && <div className="policy">
        <p>배송 완료일 {comparison.cases[opened].deliveredOn || '미확인'} · 판단 기준일 {comparison.cases[opened].assessedOn}</p>
        <p><strong>현재 답변</strong> {comparison.cases[opened].before.draft}</p>
        <p><strong>게시 후 답변</strong> {comparison.cases[opened].after.draft}</p>
      </div>}
    </>}
  </section>;
}

function Desk() {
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
  const guide = result?.guide?.id === guideId ? result.guide : manualGuide;
  const latestReviewGuide = data.guides.find(item => item.id === result?.guide?.id);
  const stale = latestReviewGuide?.version > result?.guide?.version;

  function refreshReview() {
    return run(async () => {
      const review = await api('/recommend', 'POST', { orderId, text });
      await reload();
      setComparisonDraft(review);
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

  return <>
    <header><div className="shell"><p className="brand">고객 운영</p><h1>커머스 상담 데스크</h1></div></header>
    <main className="shell">
      <div className="feedback" aria-live="polite">
        {busy && <p role="status">처리 중입니다…</p>}
        {notice && <p role="status">{notice}</p>}
        {error && <p role="alert">{error}</p>}
      </div>
      <fieldset disabled={busy}>
        <div className="workspace">
          <div className="column">
            <section>
              <h2>고객 문의</h2>
              <div className="samples" aria-label="예시 문의">
                {samples.map(([id, message, label]) => <button className="secondary" key={id} onClick={() => {
                  setOrderId(id);
                  setText(message);
                  analyze(id, message, true);
                }}>{label}</button>)}
              </div>
              <form onSubmit={event => { event.preventDefault(); analyze(orderId, text, true); }}>
                <label>주문 목록<select value={orderId} onChange={event => {
                  setOrderId(event.target.value);
                  clearReview();
                }}>
                  {data.orders.map(item => <option key={item.id} value={item.id}>{item.id} · {item.customer}</option>)}
                </select></label>
                <button type="button" className="secondary" disabled={!orderId} onClick={() => run(async () => {
                  const generated = await api('/inquiries/generate', 'POST', { orderId });
                  setText(generated.text);
                  clearReview();
                  setNotice(generated.source + (generated.model ? ' · ' + generated.model : '') +
                    ' — 가상 고객 문의입니다. 내용을 확인한 뒤 문의 접수 및 분석을 누르세요.');
                })}>AI 고객 문의 만들기</button>
                <p className="muted">선택한 주문 상태에 맞는 가상 문의를 만듭니다. 다시 누르면 새로 생성하며, AI 연결이 없으면 기본 예시를 사용합니다.</p>
                <label>고객 메시지<textarea required maxLength={2000} rows="4" value={text}
                  onChange={event => { setText(event.target.value); clearReview(); }}
                  placeholder="접수한 문의 내용을 입력하세요." /></label>
                <button disabled={!orderId || !text.trim()}>문의 접수 및 분석</button>
              </form>
            </section>
            <section>
              <div className="document"><h2>접수된 문의</h2>
                <button className="secondary" onClick={() => run(refreshInbox)}>목록 새로고침</button>
              </div>
              {inbox.length === 0 && <p className="muted">접수된 문의가 없습니다.</p>}
              <ul className="inbox">{inbox.map(ticket => <li key={ticket.id}>
                <button className="secondary" onClick={() => {
                  const { orderId: id, text: message } = ticket.inquiry;
                  setOrderId(id);
                  setText(message);
                  analyze(id, message);
                }}>{ticket.inquiry.orderId} · {ticket.inquiry.text}</button>
              </li>)}</ul>
            </section>
            {order && <section>
              <h2>주문 정보</h2>
              <p>{order.id} · {order.customer} <strong className="status">{order.status}</strong></p>
              {order.status === '배송 완료' && <p>배송 완료일 {order.deliveredOn || '확인 필요'}</p>}
              {selection?.error && <p role="alert">{selection.error}</p>}
              {detail && <>
                <h3>주문 상품</h3>
                <ul>{detail.items.map(item => <li key={item.lineNumber}>
                  {item.productName} · {won.format(item.unitPriceWon)} × {item.quantity}
                </li>)}</ul>
                <h3>결제</h3>
                {detail.payment ? <p>{detail.payment.id} · {won.format(detail.payment.amountWon)} · {
                  detail.payment.status === 'CANCELLED' ? '결제 취소 완료' : '결제 완료'
                }</p> : <p>등록된 결제가 없습니다.</p>}
                {detail.returnRequest && <p>반품 접수 정책 v{detail.returnRequest.policyVersion}</p>}
              </>}
              <div className="samples">
                <button disabled={order.status !== '결제 완료'} onClick={() => perform('cancel', '결제 취소')}>결제 취소</button>
                <button disabled={order.status !== '배송 완료' || stale ||
                  (result?.decision && result.decision.outcome !== 'ELIGIBLE')}
                  onClick={() => perform('return', '변심 반품 접수')}>변심 반품 접수</button>
                {order.status === '결제 완료' && <button className="secondary" onClick={() => perform('ship', '모의 출고')}>모의 출고</button>}
              </div>
              <h3>처리 이력</h3>
              {data.events.filter(event => event.orderId === orderId).length === 0 && <p className="muted">아직 처리 기록이 없습니다.</p>}
              <ul>{data.events.filter(event => event.orderId === orderId).map(event =>
                <li key={event.time}>{event.description} · {new Date(event.time).toLocaleString('ko-KR')}</li>)}</ul>
            </section>}
          </div>
          <div className="column">
            <section>
              <h2>답변 및 조작 가이드</h2>
              {result ? <p>{result.message} <span className="status">
                {result.source}{result.model && ' · ' + result.model}
              </span></p> :
                <p className="muted">문의를 접수하면 답변 초안과 적용할 문서를 확인할 수 있습니다.</p>}
              {stale && <div className="policy" role="status">
                <p>초안 근거 v{result.guide.version} 이후 v{latestReviewGuide.version} 정책이 게시됐습니다.</p>
                <button className="secondary" onClick={refreshReview}>최신 정책으로 새 초안 확인</button>
              </div>}
              {comparisonDraft && <div className="policy">
                <h3>새 초안 {comparisonDraft.guide && '· v' + comparisonDraft.guide.version}</h3>
                <p>{comparisonDraft.draft || '새 초안을 찾지 못했습니다.'}</p>
                <button disabled={!comparisonDraft.draft || comparisonDraft.guide?.version !== latestReviewGuide?.version}
                  onClick={() => {
                    setDraft(comparisonDraft.draft);
                    setResult(comparisonDraft);
                    setGuideId(comparisonDraft.guide?.id || '');
                    setComparisonDraft(null);
                  }}>새 초안 적용</button>
              </div>}
              {result?.decision && <p><strong>{result.decision.label}</strong> · {result.decision.reason}</p>}
              {result?.guide && <div className="policy-excerpts">
                <div className="document">
                  <h3>관련 정책 발췌</h3>
                  {result.excerptSource && <span className="status">{result.excerptSource}</span>}
                </div>
                <p className="muted">{result.guide.title} · v{result.guide.version}</p>
                {result.excerpts?.length ? result.excerpts.map(excerpt => <blockquote key={excerpt.id}>
                  {excerpt.heading && <strong>{excerpt.heading}</strong>}
                  <p>{excerpt.text}</p>
                </blockquote>) : <p>이 문의에 바로 적용할 수 있는 정책 구절을 찾지 못했습니다.</p>}
                <button className="secondary" onClick={() => setBookChapter(result.guide)}>근거 정책서 열기</button>
              </div>}
              {result?.plan && <div>
                <h3>AI 대응 방안</h3>
                <p className="policy">{result.plan}</p>
              </div>}
              {result && draft && <label>고객 답변 초안<textarea rows="5" value={draft} onChange={event => setDraft(event.target.value)} /></label>}
              {result && draft && <button disabled={stale} className="secondary" onClick={() => run(async () => {
                await navigator.clipboard.writeText(draft);
                setNotice('답변을 복사했습니다.');
              })}>답변 복사</button>}
              <label>참고 문서<select value={guideId} onChange={event => setGuideId(event.target.value)}>
                <option value="">문서 선택</option>
                {data.guides.map(item => <option key={item.id} value={item.id}>{item.title}</option>)}
              </select></label>
              {guide && <>
                <div className="document"><strong>{guide.title} · v{guide.version}</strong>
                  <button className="secondary" onClick={() => setBookChapter(guide)}>정책 확인</button>
                </div>
                <h3>프로그램 조작 방법</h3>
                <ol>{guide.steps.map(step => <li key={step}>{step}</li>)}</ol>
              </>}
            </section>
            <PolicyEditor guides={data.guides} openBook={setBookChapter}
              preview={(edit, show) => run(async () => show(await api('/guides/return/impact', 'POST', edit)))}
              publish={(id, edit) => run(async () => {
              try {
                const published = await api('/guides/' + id, 'PUT', edit);
                setNotice(published.title + ' v' + published.version + ' 게시 완료');
              } finally {
                await reload();
              }
            })} />
          </div>
        </div>
      </fieldset>
    </main>
    {bookChapter && <PolicyBook initial={bookChapter} guides={data.guides}
      loadVersions={loadPolicyVersions} close={() => setBookChapter(null)} />}
  </>;
}

createRoot(document.getElementById('root')).render(<Desk />);
