import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;

import '../models/widget_content.dart';

/// Place search via Open-Meteo geocoding, which takes a town, an area or a
/// postcode. Forecasts are fetched natively (data/Weather.kt).
class WeatherService {
  WeatherService([http.Client? client]) : _client = client ?? http.Client();

  static const timeout = Duration(seconds: 15);

  final http.Client _client;

  Future<List<City>> searchCities(String query) async {
    final uri = Uri.https('geocoding-api.open-meteo.com', '/v1/search', {
      'name': query,
      'count': '10',
      'format': 'json',
    });
    final http.Response res;
    try {
      res = await _client.get(uri).timeout(timeout);
    } on TimeoutException {
      throw const WeatherException.offline();
    } on http.ClientException {
      throw const WeatherException.offline();
    }
    if (res.statusCode != 200) {
      throw WeatherException('City search failed (${res.statusCode})');
    }
    final body = jsonDecode(res.body) as Map<String, dynamic>;
    final results = (body['results'] as List<dynamic>?) ?? const [];
    return [
      for (final r in results.cast<Map<String, dynamic>>())
        City(
          name: r['name'] as String,
          // Enough to tell places of one name apart; a city that is its own
          // district or state is named once.
          region: {
            r['admin2'],
            r['admin1'],
            r['country'],
          }.whereType<String>().join(', '),
          latitude: (r['latitude'] as num).toDouble(),
          longitude: (r['longitude'] as num).toDouble(),
          zone: r['timezone'] as String?,
        ),
    ];
  }
}

class WeatherException implements Exception {
  const WeatherException(this.message);
  const WeatherException.offline()
    : message = 'No connection. Check the internet and try again.';
  final String message;
  @override
  String toString() => message;
}
