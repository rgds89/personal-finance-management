{{flutter_js}}
{{flutter_build_config}}

_flutter.loader.load({
  config: {
    // Fontes de fallback só do próprio app (AD-14): o padrão do engine é a
    // internet. Glifo que falte nas fontes empacotadas não é baixado de fora.
    fontFallbackBaseUrl: 'assets/fonts/fallback/',
  },
});
