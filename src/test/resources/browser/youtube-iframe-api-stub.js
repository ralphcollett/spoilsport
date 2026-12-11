// Stands in for https://www.youtube.com/iframe_api in browser tests. Tests drive the fake player through window.__yt.
window.__yt = { duration: 120, time: 0, options: null, stopped: false, destroyed: false, events: null };
window.YT = {
  PlayerState: { ENDED: 0, PLAYING: 1, PAUSED: 2 },
  Player: function (elementId, options) {
    var frame = document.createElement('iframe');
    frame.id = 'yt-stub';
    document.getElementById(elementId).replaceWith(frame);
    __yt.options = options;
    __yt.events = options.events || {};
    var self = this;
    this.playVideo = function () {};
    this.stopVideo = function () { __yt.stopped = true; };
    this.destroy = function () { __yt.destroyed = true; frame.remove(); };
    this.getDuration = function () { return __yt.duration; };
    this.getCurrentTime = function () { return __yt.time; };
    setTimeout(function () { if (__yt.events.onReady) __yt.events.onReady({ target: self }); }, 0);
  }
};
window.__yt.end = function () { __yt.events.onStateChange({ data: YT.PlayerState.ENDED }); };
setTimeout(function () { if (window.onYouTubeIframeAPIReady) window.onYouTubeIframeAPIReady(); }, 0);
