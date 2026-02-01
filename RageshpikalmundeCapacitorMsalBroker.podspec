Pod::Spec.new do |s|
  s.name = 'RageshpikalmundeCapacitorMsalBroker'
  s.version = '1.0.1'
  s.summary = 'Capacitor plugin for MSAL authentication with broker support'
  s.license = 'MIT'
  s.homepage = 'https://github.com/rpragesh/capacitor-msal-broker'
  s.author = 'Ragesh Pikalmunde'
  s.source = { :git => 'https://github.com/rpragesh/capacitor-msal-broker.git', :tag => s.version.to_s }
  s.source_files = 'ios/Sources/**/*.{swift,h,m,c,cc,mm,cpp}'
  s.ios.deployment_target = '14.0'
  s.swift_version = '5.1'
  
  s.dependency 'Capacitor'
  s.dependency 'MSAL', '~> 1.4'
end
