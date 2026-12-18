const toggle = document.querySelector('.toggle-password');
toggle.addEventListener('click', () => {
  const input = toggle.parentNode.querySelector('input');
  const show = input.type === 'password';
  input.type = show ? 'text' : 'password';
  toggle.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
  toggle.setAttribute('aria-pressed', String(show));
  toggle.querySelector('use').setAttribute('href', '/assets/his/icons.svg#' + (show ? 'eye-off' : 'eye'));
});
if (window.gsap) {
  gsap.matchMedia().add('(prefers-reduced-motion: no-preference)', () => {
    gsap.from('.intro, .campus-art, .auth-card', {
      opacity: 0, y: 14, duration: .48, ease: 'power2.out', stagger: .06, clearProps: 'transform,opacity'
    });
  });
}
