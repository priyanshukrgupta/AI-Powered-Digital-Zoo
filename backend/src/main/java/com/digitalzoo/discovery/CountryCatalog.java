package com.digitalzoo.discovery;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class CountryCatalog {
    public record Country(String id,String name,double latitude,double longitude) { }
    private final List<Country> countries;
    private final Map<String,Country> byName;

    public CountryCatalog(ObjectMapper json) throws IOException {
        try(var input=new ClassPathResource("reference/countries.json").getInputStream()) {
            List<Country> loaded=json.readValue(input,new TypeReference<>() { });
            countries=loaded.stream().sorted(Comparator.comparing(Country::name)).toList();
        }
        Map<String,Country> index=new LinkedHashMap<>();
        for(var country:countries) {
            if(Math.abs(country.latitude())>90||Math.abs(country.longitude())>180||index.put(country.id(),country)!=null) {
                throw new IllegalStateException("Reference country catalogue is invalid");
            }
        }
        byName=Map.copyOf(index);
    }
    public List<Country> all() { return countries; }
    public Optional<Country> find(String country) { return Optional.ofNullable(byName.get(country)); }
    public boolean contains(String country) { return country==null||country.isBlank()||byName.containsKey(country); }
}
