import 'package:flutter/widgets.dart';

/// Toda animação do app pede a duração aqui (AD-14): com
/// `MediaQuery.disableAnimations` (`prefers-reduced-motion` no navegador), zero.
Duration motionDuration(BuildContext context, Duration duration) =>
    MediaQuery.disableAnimationsOf(context) ? Duration.zero : duration;
