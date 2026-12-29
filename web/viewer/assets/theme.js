// Presentation only. The browser and Reddit own all forms and account state.
(function () {
  'use strict';
  if (location.protocol !== 'https:' || location.hostname !== 'old.reddit.com' ||
      !/^\/r\/[A-Za-z0-9_]+\/(submit\/?$|comments\/[a-z0-9]+\/)/.test(location.pathname)) return;
  if (!document.body || !document.head || document.getElementById('revival-appearance')) return;
  if (!document.querySelector('.commentarea, form.submit, .submit-page .formtabs-content')) return;
  var viewport = document.querySelector('meta[name="viewport"]');
  if (!viewport) {
    viewport = document.createElement('meta');
    viewport.name = 'viewport';
    document.head.appendChild(viewport);
  }
  viewport.content = 'width=device-width, initial-scale=1';
  var style = document.createElement('style');
  style.id = 'revival-appearance';
  style.textContent = [
    "html,body{margin:0!important;width:auto!important;min-width:0!important;background:#171a1e!important;color:#e9edf2!important;font:14px/1.36 Roboto,sans-serif!important;overflow-wrap:break-word}",
    "#sr-header-area,.side,.debuginfo,.listing-chooser,.footer-parent,.promotedlink .thumbnail,.midcol,.link .rank,.panestack-title+.menuarea .spacer{display:none!important}",
    "#header{background:#212529!important;height:auto!important;min-height:36px!important;border:0!important;padding:5px!important;position:static!important}",
    "#header-bottom-left{background:none!important;height:auto!important;padding:2px!important}",
    "#header-bottom-left .tabmenu,#header-img,.tabmenu li a[href*=\"/duplicates/\"]{display:none!important}",
    "#header-bottom-right{float:none!important;background:none!important;display:block!important;position:static!important;white-space:normal!important;color:#b8c7d5!important}",
    ".pagename,.pagename a{font-size:16px!important;font-weight:500!important;color:white!important}",
    "a,.md a{color:#9fccf4!important}",
    "body>.content,body.with-listing-chooser>.content,.content[role=main]{display:block!important;float:none!important;margin:0!important;padding:8px!important;width:auto!important;min-width:0!important;background:none!important}",
    ".content *,.content *:before,.content *:after{box-sizing:border-box!important;max-width:100%!important;min-width:0!important}",
    ".content .entry,.thing .entry,.commentarea,.content .formtabs-content,.content .roundfield,.usertext-edit,.usertext-edit>div,.formtabs-content .spacer,.content .infobar,.content .tabmenu,.content .submit-page,.content .submit_text,.content .submit_text.enabled,#link-desc,#text-desc,form.submit{margin:0!important;padding:5px 0!important;width:auto!important;float:none!important;border:0!important;background:none!important;color:#ecf0f6!important}",
    ".thing .usertext-body .md,.content .md,.content .md p,.content .md li,.content .md blockquote,.roundfield .title,.roundfield .gray,.formtabs-content .infobar,.thing a.title,.content h1,.content h2{color:#e9edf2!important;background:none!important;border:none!important;font-size:14px!important;line-height:1.4!important;word-wrap:break-word!important}",
    ".content .title,.thing a.title{font-size:16px!important;font-weight:500!important}",
    ".content .md,.content .md p{margin:4px 0!important;padding:0!important}",
    ".thing .tagline,.thing .tagline .author{font-size:12px!important;color:#c1d3e8!important}",
    ".commentarea .comment{padding:3px 5px!important;margin:0 0 6px!important;background:#202327!important;border-bottom:1px solid #373c40!important}",
    ".comment .child{margin:0!important;padding-left:4px!important;border-left:2px solid #515c67!important}",
    ".comment .child .child .child .child{border-left:0!important;padding-left:0!important}",
    ".thing .buttons,.content .tabmenu,.content .tabmenu li,.content ul.flat-list,.content .flat-list li,.content .flat-list li a{white-space:normal!important;padding:0!important;margin:0!important}",
    ".thing .buttons li a,.content .tabmenu li a,.content .flat-list li a,.content .cancel{display:inline-block!important;font-size:12px!important;line-height:30px!important;padding:1px 5px!important;color:#b5cce4!important;background:none!important;border:none!important}",
    ".thing .buttons li a[onclick*=\"reply\"],.content .tabmenu li.selected a{color:white!important;box-shadow:inset 0 -2px 0 #ff632d!important}",
    ".content .usertext-edit textarea,.content .roundfield textarea,.content .roundfield input[type=text],.content #sr-autocomplete,.content #url,.content input[name=title],.content textarea[name=title]{width:100%!important;display:block!important;min-height:38px!important;border:1px solid #4d5a68!important;background:#282f35!important;color:white!important;font-size:16px!important;line-height:1.3!important;border-radius:3px!important;padding:7px!important;margin:5px 0!important}",
    ".content .usertext-edit textarea,.content textarea[name=text]{min-height:86px!important}",
    ".content .roundfield-content,.content .roundfield-content .usertext,.content .usertext-edit .bottom-area,.content form,.content .usertext-edit .usertext-buttons{width:100%!important}",
    ".content input[type=submit],.content button[type=submit],.content .usertext-buttons button.save,.content form.submit .btn,.content form.submit button[type=submit]{background:#1479c6!important;color:white!important;border-radius:3px!important;border:none!important;font:600 14px Roboto,sans-serif!important;padding:9px 14px!important;min-height:36px!important}",
    ".content .error,.content .error a,.content .error-message{color:#ffab90!important}",
    ".content img,.content video{max-width:100%!important;height:auto!important}",
    "#sr-drop-down,.content select,.content option,.content .autocomplete,.content .sr-list,.content .infobar a{background:#282f35!important;color:#dceaf5!important}"
  ].join('\n');
  document.head.appendChild(style);
}());
