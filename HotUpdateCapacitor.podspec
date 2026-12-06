Pod::Spec.new do |s|
  s.name = 'HotUpdateCapacitor'
  s.version = '1.1.0'
  s.summary = 'Signed native web asset updates for Capacitor'
  s.homepage = 'https://github.com/phiasco12/hot-update-capacitor'
  s.license = { :type => 'Proprietary', :text => 'See repository licensing terms.' }
  s.author = 'Hot Update'
  s.source = { :git => 'https://github.com/phiasco12/hot-update-capacitor.git', :tag => s.version.to_s }
  s.source_files = 'ios/**/*.{h,m}'
  s.ios.deployment_target = '13.0'
  s.requires_arc = true
  s.frameworks = 'Security', 'UIKit', 'QuartzCore', 'WebKit'
  s.dependency 'Capacitor'
end
