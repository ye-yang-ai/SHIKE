// 专注状态机。时间由调用方传入，以便重放事件和验证边界时刻。
const FocusMachine = (() => {
  const transitions = {
    idle: { start: 'running' },
    running: { pause: 'paused', expire: 'completed', simulate: 'completed', stop: 'interrupted' },
    paused: { resume: 'running', simulate: 'completed', stop: 'interrupted' },
    completed: { acknowledge: 'idle' },
    interrupted: { acknowledge: 'idle' }
  };

  function remaining(state, now) {
    if (state.mode !== 'running') return state.remaining;
    return Math.max(0, Math.min(state.remaining, state.deadline - now));
  }

  function transition(state, event, now) {
    const left = remaining(state, now);
    // 后台唤醒时，截止时间可能先于点击事件到达。
    if (state.mode === 'running' && left === 0) event = 'expire';
    const next = transitions[state.mode]?.[event];
    if (!next || (event === 'expire' && left > 0)) return state;
    const duration = state.minutes * 60000;
    switch (next) {
      case 'running':
        return { ...state, mode: next, deadline: now + left };
      case 'paused':
        return { ...state, mode: next, remaining: left, deadline: 0 };
      case 'idle':
        return { ...state, mode: next, remaining: duration, deadline: 0 };
      default: {
        const complete = next === 'completed';
        const record = {
          task: state.task, ms: complete ? duration : duration - left,
          time: event === 'expire' ? state.deadline : now,
          complete, demo: event === 'simulate'
        };
        return { ...state, mode: next, remaining: complete ? 0 : left,
          deadline: 0, records: [record, ...state.records] };
      }
    }
  }
  return { remaining, transition };
})();
