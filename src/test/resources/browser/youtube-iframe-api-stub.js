// Stands in for https://www.youtube.com/iframe_api in browser tests. Tests drive the fake player through window.__yt.
// Set window.__ytAutoplayBlocked (e.g. in an init script) to make the first playVideo() call do nothing, as a
// browser blocking autoplay would; later calls (from a click) play.
window.__yt = { duration: 120, time: 0, options: null, stopped: false, destroyed: false, events: null, playCalls: 0, pauseCalls: 0 };
window.YT = {
  PlayerState: { ENDED: 0, PLAYING: 1, PAUSED: 2, BUFFERING: 3 },
  Player: function (elementId, options) {
    var frame = document.createElement('iframe');
    frame.id = 'yt-stub';
    document.getElementById(elementId).replaceWith(frame);
    __yt.options = options;
    __yt.events = options.events || {};
    var self = this;
    this.playVideo = function () {
      __yt.playCalls++;
      if (window.__ytAutoplayBlocked && __yt.playCalls === 1) return;
      setTimeout(function () { __yt.state(YT.PlayerState.PLAYING); }, 0);
    };
    this.pauseVideo = function () { __yt.pauseCalls++; setTimeout(function () { __yt.state(YT.PlayerState.PAUSED); }, 0); };
    this.getIframe = function () { return frame; };
    this.stopVideo = function () { __yt.stopped = true; };
    this.destroy = function () { __yt.destroyed = true; frame.remove(); };
    this.getDuration = function () { return __yt.duration; };
    this.getCurrentTime = function () { return __yt.time; };
    // Set window.__ytSlowReady to hold the player back until the test calls __yt.ready().
    __yt.ready = function () { if (__yt.events.onReady) __yt.events.onReady({ target: self }); };
    if (!window.__ytSlowReady) setTimeout(__yt.ready, 0);
  }
};
window.__yt.state = function (state) { __yt.current = state; if (__yt.events.onStateChange) __yt.events.onStateChange({ data: state }); };
window.__yt.end = function () { __yt.state(YT.PlayerState.ENDED); };
// The progress YouTube's player posts to the page: an advert's own length while one plays, else the video's.
window.__yt.progress = function (current, duration) {
  window.dispatchEvent(new MessageEvent('message', {
    source: document.getElementById('yt-stub').contentWindow,
    data: JSON.stringify({ event: 'infoDelivery', info: { progressState: { current: current, duration: duration } } })
  }));
};
window.__yt.pause = function () { __yt.state(YT.PlayerState.PAUSED); };
window.__yt.resume = function () { __yt.state(YT.PlayerState.PLAYING); };
setTimeout(function () { if (window.onYouTubeIframeAPIReady) window.onYouTubeIframeAPIReady(); }, 0);
