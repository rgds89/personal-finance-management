import 'package:material_ui/material_ui.dart';

import '../core/theme/tokens.dart';

/// Anel de foco em cobre em volta de [child], quando o foco está nele ou num
/// descendente e a navegação é por teclado ou mouse. Com [fromAncestor], o foco é
/// o do controle que envolve o anel, como o de uma aba, que não deixa envolvê-lo
/// por fora.
class FocusRing extends StatefulWidget {
  const FocusRing({
    super.key,
    required this.child,
    this.radius = AppRadius.md,
    this.fromAncestor = false,
  });

  final Widget child;
  final double radius;
  final bool fromAncestor;

  @override
  State<FocusRing> createState() => _FocusRingState();
}

class _FocusRingState extends State<FocusRing> {
  bool _focused = false;

  @override
  void initState() {
    super.initState();
    FocusManager.instance.addHighlightModeListener(_onHighlightMode);
  }

  @override
  void dispose() {
    FocusManager.instance.removeHighlightModeListener(_onHighlightMode);
    super.dispose();
  }

  void _onHighlightMode(FocusHighlightMode mode) => setState(() {});

  @override
  Widget build(BuildContext context) {
    final focused = widget.fromAncestor
        ? Focus.maybeOf(context)?.hasPrimaryFocus ?? false
        : _focused;
    final visible =
        focused &&
        FocusManager.instance.highlightMode == FocusHighlightMode.traditional;
    return Focus(
      canRequestFocus: false,
      skipTraversal: true,
      includeSemantics: false,
      onFocusChange: (focused) => setState(() => _focused = focused),
      child: CustomPaint(
        foregroundPainter: visible
            ? _RingPainter(
                color: Theme.of(context).colorScheme.tertiary,
                radius: widget.radius,
              )
            : null,
        child: widget.child,
      ),
    );
  }
}

class _RingPainter extends CustomPainter {
  const _RingPainter({required this.color, required this.radius});

  final Color color;
  final double radius;

  @override
  void paint(Canvas canvas, Size size) {
    // Afastado do filho: a linha fica toda fora dele.
    final rect = (Offset.zero & size).inflate(
      AppFocus.offset + AppFocus.width / 2,
    );
    canvas.drawRRect(
      RRect.fromRectAndRadius(rect, Radius.circular(radius + AppFocus.offset)),
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = AppFocus.width
        ..color = color,
    );
  }

  @override
  bool shouldRepaint(_RingPainter old) =>
      old.color != color || old.radius != radius;
}
