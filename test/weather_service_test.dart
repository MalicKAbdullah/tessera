import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:tessera/src/features/widgets/services/weather_service.dart';

void main() {
  test('a found city carries its time zone', () async {
    final service = WeatherService(
      MockClient(
        (request) async => http.Response(
          jsonEncode({
            'results': [
              {
                'name': 'Tokyo',
                'country': 'Japan',
                'latitude': 35.6895,
                'longitude': 139.69171,
                'timezone': 'Asia/Tokyo',
              },
            ],
          }),
          200,
        ),
      ),
    );
    expect((await service.searchCities('Tokyo')).single.zone, 'Asia/Tokyo');
  });
}
