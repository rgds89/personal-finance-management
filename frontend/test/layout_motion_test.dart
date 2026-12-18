import 'package:finance_app/core/layout/window_class.dart';
import 'package:finance_app/shared/navigation_rail.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

void main() {
  test('classes de largura do M3', () {
    expect(WindowClass.fromWidth(599), WindowClass.compact);
    expect(WindowClass.fromWidth(600), WindowClass.medium);
    expect(WindowClass.fromWidth(839), WindowClass.medium);
    expect(WindowClass.fromWidth(840), WindowClass.expanded);
  });

  testWidgets('ao recolher o menu, os ícones não saem do lugar', (
    tester,
  ) async {
    await pumpSignedIn(tester, familiar);
    double x() => tester.getCenter(find.byIcon(Icons.home_outlined)).dx;
    final rest = x();

    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();
    expect(x(), rest);

    await tester.tap(find.byIcon(Icons.menu_open));
    await tester.pump();
    // A gaveta ainda está fechando.
    await tester.pump(const Duration(milliseconds: 100));
    expect(x(), rest);
    await tester.pumpAndSettle();
  });

  for (final reduced in [false, true]) {
    testWidgets('disableAnimations: $reduced', (tester) async {
      tester.platformDispatcher.accessibilityFeaturesTestValue =
          FakeAccessibilityFeatures(disableAnimations: reduced);
      addTearDown(
        tester.platformDispatcher.clearAccessibilityFeaturesTestValue,
      );
      await pumpSignedIn(tester, familiar);
      double width() => tester.getSize(find.byType(AppNavigationRail)).width;

      await tester.tap(find.byIcon(Icons.menu));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 1));

      // Sem movimento reduzido a gaveta ainda está abrindo.
      expect(width(), reduced ? 360 : lessThan(360));
      expect(
        tester
            .widget<AnimatedContainer>(find.byType(AnimatedContainer))
            .duration,
        reduced ? Duration.zero : const Duration(milliseconds: 200),
      );
      await tester.pumpAndSettle();
    });
  }
}
